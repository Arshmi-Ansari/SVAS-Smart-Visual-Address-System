const express = require("express");
require("dotenv").config();

const { db, auth } = require("./firebase");

const app = express();

const sellerOrderRoutes = require("./routes/sellerOrderRoutes");

const deliveryRoutes = require("./routes/deliveryRoutes");

app.use(express.json());

app.use("/seller-orders", sellerOrderRoutes);

app.use("/delivery", deliveryRoutes);

app.get("/", (req, res) => {
    res.send("SVAS Backend is running!");
});

app.get("/test-firebase", async (req, res) => {
    try {
        await auth.listUsers(1);

        res.status(200).json({
            success: true,
            message: "Firebase connected successfully!"
        });

    } catch (error) {
        console.error("Firebase Error:", error.message);

        res.status(500).json({
            success: false,
            message: "Firebase connection failed"
        });
    }
});

const cloudinary = require("./cloudinary");
const verifyToken = require("./middleware/authMiddleware");

// Secure Cloudinary upload signature
app.post("/generate-upload-signature", verifyToken, async (req, res) => {

    try {
        const timestamp = Math.floor(Date.now() / 1000);

        // User-specific folder
        const folder = `svas/visual_address/${req.user.uid}`;

        // Fixed parameters: client cannot choose these
        const paramsToSign = {
            timestamp: timestamp,
            folder: folder,
            type: "authenticated",
            upload_preset: process.env.CLOUDINARY_UPLOAD_PRESET
        };

        const signature = cloudinary.utils.api_sign_request(
            paramsToSign,
            process.env.CLOUDINARY_API_SECRET
        );

        res.status(200).json({
            success: true,
            signature: signature,
            timestamp: timestamp,
            apiKey: process.env.CLOUDINARY_API_KEY,
            cloudName: process.env.CLOUDINARY_CLOUD_NAME,
            folder: folder,
            type: "authenticated",
            uploadPreset: process.env.CLOUDINARY_UPLOAD_PRESET
        });

    } catch (error) {
        console.error("Signature error:", error.message);

        res.status(500).json({
            success: false,
            message: "Could not generate upload signature"
        });
    }
});

const PORT = process.env.PORT || 3000;

app.listen(PORT, () => {
    console.log(`SVAS Backend running on port ${PORT}`);
});