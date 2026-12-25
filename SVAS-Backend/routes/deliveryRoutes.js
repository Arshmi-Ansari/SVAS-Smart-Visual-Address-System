const express = require("express");
const router = express.Router();

const { db } = require("../firebase");
const verifyToken = require("../middleware/authMiddleware");
const cloudinary = require("../cloudinary");

// Check whether user is an approved delivery partner
const verifyDeliveryPartner = async (req, res, next) => {
    try {
        const userDoc = await db.collection("users")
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
            user.role !== "delivery" ||
            user.approvalStatus !== "APPROVED"
        ) {
            return res.status(403).json({
                success: false,
                message: "Approved delivery partner access required"
            });
        }

        next();

    } catch (error) {
        res.status(500).json({
            success: false,
            message: error.message
        });
    }
};


// Check whether user is Admin
const verifyAdmin = async (req, res, next) => {
    try {
        const userDoc = await db.collection("users")
            .doc(req.user.uid)
            .get();

        if (!userDoc.exists || userDoc.data().role !== "admin") {
            return res.status(403).json({
                success: false,
                message: "Admin access required"
            });
        }

        next();

    } catch (error) {
        res.status(500).json({
            success: false,
            message: error.message
        });
    }
};


// 1. ADMIN ASSIGNS ORDER TO DELIVERY PARTNER
router.post(
    "/assign",
    verifyToken,
    verifyAdmin,
    async (req, res) => {

        try {
            const { sellerOrderId, deliveryPartnerId } = req.body;

            if (!sellerOrderId || !deliveryPartnerId) {
                return res.status(400).json({
                    success: false,
                    message: "sellerOrderId and deliveryPartnerId are required"
                });
            }

            const orderRef = db.collection("sellerOrders")
                .doc(sellerOrderId);

            const partnerRef = db.collection("users")
                .doc(deliveryPartnerId);

            await db.runTransaction(async (transaction) => {

                const orderDoc = await transaction.get(orderRef);
                const partnerDoc = await transaction.get(partnerRef);

                if (!orderDoc.exists) {
                    throw new Error("SELLER_ORDER_NOT_FOUND");
                }

                if (!partnerDoc.exists) {
                    throw new Error("DELIVERY_PARTNER_NOT_FOUND");
                }

                const order = orderDoc.data();
                const partner = partnerDoc.data();

                if (
                    partner.role !== "delivery" ||
                    partner.approvalStatus !== "APPROVED"
                ) {
                    throw new Error("PARTNER_NOT_APPROVED");
                }

                if (order.orderStatus !== "READY_FOR_PICKUP") {
                    throw new Error("ORDER_NOT_READY");
                }

                if (order.deliveryPartnerId) {
                    throw new Error("ORDER_ALREADY_ASSIGNED");
                }

                const now = Date.now();

                transaction.update(orderRef, {
                    deliveryPartnerId: deliveryPartnerId,
                    deliveryStatus: "ASSIGNED",
                    assignedAt: now,
                    deliveryUpdatedAt: now
                });

                const parentOrderRef = db.collection("orders")
                    .doc(order.orderId);

                transaction.update(parentOrderRef, {
                    [`deliveryStatuses.${order.sellerId}`]: "ASSIGNED"
                });
            });

            res.status(200).json({
                success: true,
                message: "Order assigned successfully"
            });

        } catch (error) {
            console.error("Assignment error:", error.message);

            res.status(400).json({
                success: false,
                message: error.message
            });
        }
    }
);


// 2. DELIVERY PARTNER GETS ASSIGNED ORDERS
router.get(
    "/my-orders",
    verifyToken,
    verifyDeliveryPartner,
    async (req, res) => {

        try {
            const snapshot = await db.collection("sellerOrders")
                .where("deliveryPartnerId", "==", req.user.uid)
                .get();

            const orders = await Promise.all(
                snapshot.docs.map(async (doc) => {

                    const order = doc.data();

                    const parentOrder = await db.collection("orders")
                        .doc(order.orderId)
                        .get();

                    const parentData = parentOrder.exists
                        ? parentOrder.data()
                        : {};

                    return {
                        sellerOrderId: doc.id,
                        ...order,
                        deliveryAddress: parentData.deliveryAddress || "",
                        phone: parentData.phone || "",
                        hasVisualAddress: !!parentData.visualAddress?.publicId
                    };
                })
            );

            res.status(200).json({
                success: true,
                count: orders.length,
                orders: orders
            });

        } catch (error) {
            console.error("Fetch delivery orders error:", error.message);

            res.status(500).json({
                success: false,
                message: error.message
            });
        }
    }
);

// 3. DELIVERY PARTNER ACCESSES CUSTOMER VISUAL ADDRESS
router.get(
    "/:sellerOrderId/visual-address",
    verifyToken,
    verifyDeliveryPartner,
    async (req, res) => {

        try {
            const { sellerOrderId } = req.params;

            // Find seller order
            const orderDoc = await db.collection("sellerOrders")
                .doc(sellerOrderId)
                .get();

            if (!orderDoc.exists) {
                return res.status(404).json({
                    success: false,
                    message: "Order not found"
                });
            }

            const order = orderDoc.data();

            // Verify assigned delivery partner
            if (order.deliveryPartnerId !== req.user.uid) {
                return res.status(403).json({
                    success: false,
                    message: "You are not assigned to this order"
                });
            }

            // Block access after delivery
            if (order.deliveryStatus === "DELIVERED") {
                return res.status(403).json({
                    success: false,
                    message: "Visual Address access has expired"
                });
            }

            // Get parent order
            const parentOrderDoc = await db.collection("orders")
                .doc(order.orderId)
                .get();

            if (!parentOrderDoc.exists) {
                return res.status(404).json({
                    success: false,
                    message: "Customer order not found"
                });
            }

            const parentOrder = parentOrderDoc.data();
            const visualAddress = parentOrder.visualAddress;

            if (!visualAddress || !visualAddress.publicId) {
                return res.status(404).json({
                    success: false,
                    message: "Visual Address not available"
                });
            }

            // Verify authenticated asset
            if (visualAddress.type !== "authenticated") {
                return res.status(403).json({
                    success: false,
                    message: "Invalid Visual Address security type"
                });
            }

            // Ensure asset belongs to this customer's folder
            const expectedFolder =
                `svas/visual_address/${order.customerId}/`;

            if (!visualAddress.publicId.startsWith(expectedFolder)) {
                return res.status(403).json({
                    success: false,
                    message: "Invalid Visual Address ownership"
                });
            }

            if (
                !["image", "video"].includes(visualAddress.resourceType) ||
                !visualAddress.format
            ) {
                return res.status(400).json({
                    success: false,
                    message: "Invalid Visual Address media details"
                });
            }

            // Generate signed URL valid for 5 minutes
            const expiresAt = Math.floor(Date.now() / 1000) + 300;

            const signedUrl = cloudinary.utils.private_download_url(
                visualAddress.publicId,
                visualAddress.format,
                {
                    resource_type: visualAddress.resourceType,
                    type: "authenticated",
                    expires_at: expiresAt
                }
            );

            res.status(200).json({
                success: true,
                message: "Visual Address access granted",
                resourceType: visualAddress.resourceType,
                url: signedUrl,
                expiresAt: expiresAt
            });

        } catch (error) {

            console.error(
                "Visual Address access error:",
                error.message
            );

            res.status(500).json({
                success: false,
                message: "Unable to access Visual Address"
            });
        }
    }
);

// 3. DELIVERY PARTNER UPDATES DELIVERY STATUS
router.patch(
    "/:sellerOrderId/status",
    verifyToken,
    verifyDeliveryPartner,
    async (req, res) => {

        try {
            const { sellerOrderId } = req.params;
            const { deliveryStatus } = req.body;

            const allowedTransitions = {
                ASSIGNED: ["PICKED_UP"],
                PICKED_UP: ["OUT_FOR_DELIVERY"],
                OUT_FOR_DELIVERY: ["DELIVERED", "DELIVERY_FAILED"],
                DELIVERY_FAILED: ["OUT_FOR_DELIVERY"],
                DELIVERED: []
            };

            if (!deliveryStatus) {
                return res.status(400).json({
                    success: false,
                    message: "deliveryStatus is required"
                });
            }

            const orderRef = db.collection("sellerOrders")
                .doc(sellerOrderId);

            await db.runTransaction(async (transaction) => {

                const orderDoc = await transaction.get(orderRef);

                if (!orderDoc.exists) {
                    throw new Error("ORDER_NOT_FOUND");
                }

                const order = orderDoc.data();

                if (order.deliveryPartnerId !== req.user.uid) {
                    throw new Error("ORDER_NOT_ASSIGNED_TO_YOU");
                }

                const currentStatus = order.deliveryStatus;

                const allowed = allowedTransitions[currentStatus] || [];

                if (!allowed.includes(deliveryStatus)) {
                    throw new Error("INVALID_DELIVERY_STATUS_TRANSITION");
                }

                const now = Date.now();

                transaction.update(orderRef, {
                    deliveryStatus: deliveryStatus,
                    deliveryUpdatedAt: now
                });

                const parentOrderRef = db.collection("orders")
                    .doc(order.orderId);

                transaction.update(parentOrderRef, {
                    [`deliveryStatuses.${order.sellerId}`]: deliveryStatus
                });
            });

            res.status(200).json({
                success: true,
                message: "Delivery status updated successfully",
                deliveryStatus: deliveryStatus
            });

        } catch (error) {
            console.error("Delivery status error:", error.message);

            res.status(400).json({
                success: false,
                message: error.message
            });
        }
    }
);


module.exports = router;