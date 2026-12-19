package com.mukonongo.delivery;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;

// Modal bottom sheet with the beneficiary profile. Opens at half-screen height.
public class BeneficiarySheetFragment extends BottomSheetDialogFragment {

    public static final String TAG = "BeneficiarySheet";
    public static final String REQUEST_KEY = "beneficiary_action_result";
    public static final String RESULT_ACTION = "action";
    public static final String RESULT_BENEFICIARY_ID = "beneficiary_id";
    public static final String ACTION_CONFIRMED = "confirmed";

    private static final String ARG_BENEFICIARY_ID = "arg_beneficiary_id";

    public static BeneficiarySheetFragment newInstance(@Nullable String beneficiaryId) {
        BeneficiarySheetFragment fragment = new BeneficiarySheetFragment();
        Bundle args = new Bundle();
        args.putString(ARG_BENEFICIARY_ID, beneficiaryId);
        fragment.setArguments(args);
        return fragment;
    }

    @Override
    public int getTheme() {
        return R.style.ThemeOverlay_Mukono_BottomSheetDialog;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.bottom_sheet_beneficiary, container, false);
    }

    @Override
    public void onStart() {
        super.onStart();
        if (getDialog() instanceof BottomSheetDialog) {
            BottomSheetBehavior<FrameLayout> behavior = ((BottomSheetDialog) getDialog()).getBehavior();

            behavior.addBottomSheetCallback(new BottomSheetBehavior.BottomSheetCallback() {
                @Override
                public void onStateChanged(@NonNull View bottomSheet, int newState) {
                    if (newState == BottomSheetBehavior.STATE_HALF_EXPANDED) {
                        PerfTracker.stop(PerfTracker.TRACE_SCAN_JOURNEY);
                    }
                }

                @Override
                public void onSlide(@NonNull View bottomSheet, float slideOffset) { }
            });

            behavior.setState(BottomSheetBehavior.STATE_HALF_EXPANDED);
        }
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        PerfTracker.stopOnFirstDraw(view, PerfTracker.TRACE_SHEET_RENDER);

        String beneficiaryId = getArguments() != null
                ? getArguments().getString(ARG_BENEFICIARY_ID)
                : null;

        view.findViewById(R.id.btnConfirmDelivery).setOnClickListener(v -> {
            PerfTracker.start(PerfTracker.TRACE_CONFIRM_DELIVERY);

            Bundle result = new Bundle();
            result.putString(RESULT_ACTION, ACTION_CONFIRMED);
            result.putString(RESULT_BENEFICIARY_ID, beneficiaryId);
            getParentFragmentManager().setFragmentResult(REQUEST_KEY, result);

            if (getContext() != null) {
                Toast.makeText(getContext(), "Delivery confirmed", Toast.LENGTH_SHORT).show();
            }

            // TODO (logic team): move this stop() into the real action's success callback,
            // and use "error" in the failure callback.
            PerfTracker.stop(PerfTracker.TRACE_CONFIRM_DELIVERY, "outcome", "success");
            dismiss();
        });

        view.findViewById(R.id.btnReportIssue).setOnClickListener(v -> {
            PerfTracker.start(PerfTracker.TRACE_REPORT_TRANSITION);
            dismiss();
            new ReportIssueSheetFragment().show(requireActivity().getSupportFragmentManager(),
                    ReportIssueSheetFragment.TAG);
        });
    }
}
