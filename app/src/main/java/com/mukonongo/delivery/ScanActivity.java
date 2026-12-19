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
    private String lastDecodedBeneficiaryId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_scan);

        PerfTracker.init(this);
        barcodeScanner = BarcodeScanning.getClient();

        getSupportFragmentManager().setFragmentResultListener(
                BeneficiarySheetFragment.REQUEST_KEY,
                this,
                (requestKey, bundle) -> {
                    String action = bundle.getString(BeneficiarySheetFragment.RESULT_ACTION);
                    String id = bundle.getString(BeneficiarySheetFragment.RESULT_BENEFICIARY_ID);
                    if (BeneficiarySheetFragment.ACTION_CONFIRMED.equals(action)) {
                        String msg = (id != null && !id.isEmpty())
                                ? "Delivery confirmed for " + id
                                : "Delivery confirmed";
                        Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
                    }
                }
        );

        pickImageLauncher = registerForActivityResult(
                new ActivityResultContracts.GetContent(),
                this::handleSelectedImageUri
        );

        // Camera init: starts when the screen opens.
        // TODO (logic team): call onCameraPreviewReady() when the camera preview is actually showing.
        PerfTracker.start(PerfTracker.TRACE_CAMERA_INIT);

        // Tap scan frame to simulate a full scan (kept for UI/perf testing).
        findViewById(R.id.scanFrame).setOnClickListener(v -> {
            onCameraPreviewReady();
            onQrDetected();
            onQrDecoded();
            lastDecodedBeneficiaryId = "SAMPLE-BENEFICIARY";
            onBeneficiaryLoaded();
        });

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

                        lastDecodedBeneficiaryId = qr.getRawValue();
                        onQrDecoded();
                        // TODO: replace with real beneficiary lookup using lastDecodedBeneficiaryId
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

    private void onCameraPreviewReady() {
        PerfTracker.stop(PerfTracker.TRACE_CAMERA_INIT);
    }

    private void onQrDetected() {
        PerfTracker.start(PerfTracker.TRACE_SCAN_JOURNEY);
        PerfTracker.start(PerfTracker.TRACE_QR_DECODE);
    }

    private void onQrDecoded() {
        PerfTracker.stop(PerfTracker.TRACE_QR_DECODE);
        PerfTracker.start(PerfTracker.TRACE_BENEFICIARY_FETCH);
    }

    private void onBeneficiaryLoaded() {
        PerfTracker.stop(PerfTracker.TRACE_BENEFICIARY_FETCH, "result", "success");
        PerfTracker.start(PerfTracker.TRACE_SHEET_RENDER);

        if (getSupportFragmentManager().findFragmentByTag(BeneficiarySheetFragment.TAG) == null) {
            BeneficiarySheetFragment.newInstance(lastDecodedBeneficiaryId)
                    .show(getSupportFragmentManager(), BeneficiarySheetFragment.TAG);
        }
    }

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
        PerfTracker.discard(PerfTracker.TRACE_CAMERA_INIT);
        PerfTracker.discard(PerfTracker.TRACE_QR_DECODE);
        PerfTracker.discard(PerfTracker.TRACE_BENEFICIARY_FETCH);
        super.onDestroy();
    }
}
