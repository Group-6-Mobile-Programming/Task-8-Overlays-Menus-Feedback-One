package com.mukonongo.delivery;

import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import com.google.mlkit.vision.barcode.BarcodeScanning;
import com.google.mlkit.vision.barcode.BarcodeScanner;
import com.google.mlkit.vision.barcode.common.Barcode;
import com.google.mlkit.vision.common.InputImage;

import java.io.IOException;

// UI skeleton + gallery QR picker fallback for testing without a live camera.
public class ScanActivity extends AppCompatActivity {

    private BarcodeScanner barcodeScanner;
    private ActivityResultLauncher<String> pickImageLauncher;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_scan);

        PerfTracker.init(this);
        barcodeScanner = BarcodeScanning.getClient();

        pickImageLauncher = registerForActivityResult(
                new ActivityResultContracts.GetContent(),
                this::handleSelectedImageUri
        );

        // Camera init: starts when the screen opens.
        // TODO (logic team): call onCameraPreviewReady() when the camera preview is actually showing.
        PerfTracker.start(PerfTracker.TRACE_CAMERA_INIT);

        // Tap scan frame to simulate a full scan (kept for UI/perf testing).
        findViewById(R.id.scanFrame).setOnClickListener(v -> {
            onCameraPreviewReady();   // fake: remove when real camera exists
            onQrDetected();           // fake: call when the analyzer first sees a QR code
            onQrDecoded();            // fake: call when the decoder returns the text
            onBeneficiaryLoaded();    // fake: call when the beneficiary data is back
        });

        // Optional gallery button in activity_scan.xml (if present, wire it up).
        if (findViewById(R.id.btnPickGallery) != null) {
            findViewById(R.id.btnPickGallery).setOnClickListener(v -> launchGalleryPicker());
        }

        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
    }

    public void launchGalleryPicker() {
        pickImageLauncher.launch("image/*");
    }

    private void handleSelectedImageUri(Uri uri) {
        if (uri == null) {
            return;
        }

        onCameraPreviewReady();
        onQrDetected();

        try {
            InputImage image = InputImage.fromFilePath(this, uri);
            barcodeScanner.process(image)
                    .addOnSuccessListener(barcodes -> {
                        Barcode qr = null;
                        for (Barcode barcode : barcodes) {
                            if (barcode.getFormat() == Barcode.FORMAT_QR_CODE) {
                                qr = barcode;
                                break;
                            }
                        }

                        if (qr == null || qr.getRawValue() == null) {
                            onQrFetchOrDecodeFailed();
                            Toast.makeText(this, "No QR code found in image", Toast.LENGTH_SHORT).show();
                            return;
                        }

                        String beneficiaryId = qr.getRawValue();
                        onQrDecoded();
                        // TODO: replace with real beneficiary lookup using beneficiaryId
                        onBeneficiaryLoaded();
                    })
                    .addOnFailureListener(e -> {
                        onQrFetchOrDecodeFailed();
                        Toast.makeText(this, "Failed to read image: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                    });
        } catch (IOException e) {
            onQrFetchOrDecodeFailed();
            Toast.makeText(this, "Unable to open selected image", Toast.LENGTH_SHORT).show();
        }
    }

    // ---- Performance hooks: call these from the real scan logic ----

    /** Camera preview is visible and ready to scan. */
    private void onCameraPreviewReady() {
        PerfTracker.stop(PerfTracker.TRACE_CAMERA_INIT);
    }

    /** A QR code was just detected in a frame. Starts the end-to-end journey + decode timing. */
    private void onQrDetected() {
        PerfTracker.start(PerfTracker.TRACE_SCAN_JOURNEY);
        PerfTracker.start(PerfTracker.TRACE_QR_DECODE);
    }

    /** Decoder finished and returned the beneficiary ID. Starts the network fetch timing. */
    private void onQrDecoded() {
        PerfTracker.stop(PerfTracker.TRACE_QR_DECODE);
        PerfTracker.start(PerfTracker.TRACE_BENEFICIARY_FETCH);
    }

    /** Beneficiary data arrived; show the profile sheet. */
    private void onBeneficiaryLoaded() {
        PerfTracker.stop(PerfTracker.TRACE_BENEFICIARY_FETCH, "result", "success");
        PerfTracker.start(PerfTracker.TRACE_SHEET_RENDER); // stopped in BeneficiarySheetFragment on first draw
        new BeneficiarySheetFragment().show(getSupportFragmentManager(), BeneficiarySheetFragment.TAG);
    }

    /** Fetch failed (timeout, no network, 404...). Records the failure and drops the journey. */
    private void onBeneficiaryFetchFailed() {
        PerfTracker.stop(PerfTracker.TRACE_BENEFICIARY_FETCH, "result", "error");
        PerfTracker.discard(PerfTracker.TRACE_SCAN_JOURNEY);
    }

    private void onQrFetchOrDecodeFailed() {
        PerfTracker.discard(PerfTracker.TRACE_QR_DECODE);
        PerfTracker.discard(PerfTracker.TRACE_SCAN_JOURNEY);
    }

    @Override
    protected void onDestroy() {
        if (barcodeScanner != null) {
            barcodeScanner.close();
        }
        // Never leave half-finished traces around if the user leaves mid-scan
        PerfTracker.discard(PerfTracker.TRACE_CAMERA_INIT);
        PerfTracker.discard(PerfTracker.TRACE_QR_DECODE);
        PerfTracker.discard(PerfTracker.TRACE_BENEFICIARY_FETCH);
        super.onDestroy();
    }
}
