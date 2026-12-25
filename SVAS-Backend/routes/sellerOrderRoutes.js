const express = require("express");
const router = express.Router();

const { db } = require("../firebase");
const verifyToken = require("../middleware/authMiddleware");

// Check whether logged-in user is an approved seller
const verifySeller = async (req, res, next) => {
    try {
        const userDoc = await db
            .collection("users")
            .doc(req.user.uid)
            .get();

        if (!userDoc.exists) {
            return res.status(404).json({
                success: false,
                message: "User not found"
            });
        }

        const user = userDoc.data();

        if (
            user.role !== "seller" ||
            user.approvalStatus !== "APPROVED"
        ) {
            return res.status(403).json({
                success: false,
                message: "Only approved sellers can access this feature"
            });
        }

        next();

    } catch (error) {
        console.error(error);

        res.status(500).json({
            success: false,
            message: "Seller verification failed"
        });
    }
};

// POST: Create seller-wise orders from customer order
router.post("/create/:orderId", verifyToken, async (req, res) => {
    try {
        const customerId = req.user.uid;
        const orderId = req.params.orderId;

        const orderRef = db.collection("orders").doc(orderId);

        await db.runTransaction(async (transaction) => {

            const orderDoc = await transaction.get(orderRef);

            if (!orderDoc.exists) {
                throw new Error("ORDER_NOT_FOUND");
            }

            const order = orderDoc.data();

            // Verify order ownership
            if (order.customerId !== customerId) {
                throw new Error("UNAUTHORIZED");
            }

            if (!Array.isArray(order.items) || order.items.length === 0) {
                throw new Error("INVALID_ITEMS");
            }

            // Group products by seller
            const sellerGroups = {};

            for (const item of order.items) {

                const sellerId = item.sellerId;
                const price = Number(item.price);
                const quantity = Number(item.quantity);

                if (
                    typeof sellerId !== "string" ||
                    !sellerId ||
                    !Number.isFinite(price) ||
                    price < 0 ||
                    !Number.isInteger(quantity) ||
                    quantity <= 0
                ) {
                    throw new Error("INVALID_ITEMS");
                }

                if (!sellerGroups[sellerId]) {
                    sellerGroups[sellerId] = [];
                }

                sellerGroups[sellerId].push(item);
            }

            const sellerIds = Object.keys(sellerGroups);

            if (sellerIds.length === 0) {
                throw new Error("INVALID_ITEMS");
            }

            const sellerRefs = sellerIds.map(sellerId =>
                db.collection("sellerOrders")
                    .doc(`${orderId}_${sellerId}`)
            );

            const existingDocs = await Promise.all(
                sellerRefs.map(ref => transaction.get(ref))
            );

            const sellerStatuses = {
                ...(order.sellerStatuses || {})
            };

            sellerIds.forEach((sellerId, index) => {

                if (existingDocs[index].exists) {
                    sellerStatuses[sellerId] =
                        existingDocs[index].data().orderStatus;
                    return;
                }

                const items = sellerGroups[sellerId];

                const sellerTotal = items.reduce(
                    (sum, item) =>
                        sum + Number(item.price) * Number(item.quantity),
                    0
                );

                transaction.set(sellerRefs[index], {
                    orderId: orderId,
                    sellerId: sellerId,
                    customerId: customerId,
                    customerName: order.customerName,
                    items: items,
                    totalAmount: sellerTotal,
                    paymentMethod: order.paymentMethod,
                    paymentStatus: order.paymentStatus,
                    orderStatus: "PLACED",
                    createdAt: order.createdAt
                });

                sellerStatuses[sellerId] = "PLACED";
            });

            transaction.update(orderRef, {
                sellerStatuses: sellerStatuses
            });
        });

        res.status(200).json({
            success: true,
            message: "Seller orders created successfully"
        });

    } catch (error) {
        console.error("Seller order creation error:", error);

        if (error.message === "ORDER_NOT_FOUND") {
            return res.status(404).json({
                success: false,
                message: "Order not found"
            });
        }

        if (error.message === "UNAUTHORIZED") {
            return res.status(403).json({
                success: false,
                message: "You cannot access this order"
            });
        }

        if (error.message === "INVALID_ITEMS") {
            return res.status(400).json({
                success: false,
                message: "Invalid order items"
            });
        }

        res.status(500).json({
            success: false,
            message: "Unable to create seller orders"
        });
    }
});

// GET: Seller's own orders
router.get("/", verifyToken, verifySeller, async (req, res) => {
    try {
        const sellerId = req.user.uid;

        const snapshot = await db
            .collection("sellerOrders")
            .where("sellerId", "==", sellerId)
            .get();

        const orders = snapshot.docs.map(doc => ({
            sellerOrderId: doc.id,
            ...doc.data()
        }));

        res.status(200).json({
            success: true,
            orders: orders
        });

    } catch (error) {
        console.error(error);

        res.status(500).json({
            success: false,
            message: "Unable to fetch seller orders"
        });
    }
});


// PATCH: Update seller's own order status
router.patch("/:orderId/status", verifyToken, verifySeller, async (req, res) => {
    try {
        const sellerId = req.user.uid;
        const orderId = req.params.orderId;
        const newStatus = req.body.orderStatus;

        const allowedStatuses = [
            "CONFIRMED",
            "PROCESSING",
            "READY_FOR_PICKUP",
            "CANCELLED"
        ];

        if (!allowedStatuses.includes(newStatus)) {
            return res.status(400).json({
                success: false,
                message: "Invalid order status"
            });
        }

        const sellerOrderRef = db
            .collection("sellerOrders")
            .doc(`${orderId}_${sellerId}`);

        const orderRef = db
            .collection("orders")
            .doc(orderId);

        await db.runTransaction(async (transaction) => {

            const sellerOrderDoc = await transaction.get(sellerOrderRef);
            const orderDoc = await transaction.get(orderRef);

            if (!sellerOrderDoc.exists) {
                throw new Error("SELLER_ORDER_NOT_FOUND");
            }

            if (!orderDoc.exists) {
                throw new Error("ORDER_NOT_FOUND");
            }

            if (sellerOrderDoc.data().sellerId !== sellerId) {
                throw new Error("UNAUTHORIZED");
            }

            const currentStatus = sellerOrderDoc.data().orderStatus;

            const allowedTransitions = {
                PLACED: ["CONFIRMED", "CANCELLED"],
                CONFIRMED: ["PROCESSING", "CANCELLED"],
                PROCESSING: ["READY_FOR_PICKUP"],
                READY_FOR_PICKUP: [],
                CANCELLED: []
            };

            if (!allowedTransitions[currentStatus]?.includes(newStatus)) {
                throw new Error("INVALID_STATUS_TRANSITION");
            }

            transaction.update(sellerOrderRef, {
                orderStatus: newStatus,
                updatedAt: Date.now()
            });

            transaction.update(orderRef, {
                [`sellerStatuses.${sellerId}`]: newStatus
            });
        });

        res.status(200).json({
            success: true,
            message: "Order status updated successfully",
            orderStatus: newStatus
        });

    } catch (error) {
        console.error(error);

        if (error.message === "SELLER_ORDER_NOT_FOUND") {
            return res.status(404).json({
                success: false,
                message: "Seller order not found"
            });
        }

        if (error.message === "ORDER_NOT_FOUND") {
            return res.status(404).json({
                success: false,
                message: "Original order not found"
            });
        }

        if (error.message === "INVALID_STATUS_TRANSITION") {
            return res.status(400).json({
                success: false,
                message: "This status transition is not allowed"
            });
        }

        res.status(500).json({
            success: false,
            message: "Unable to update order status"
        });
    }
});

module.exports = router;