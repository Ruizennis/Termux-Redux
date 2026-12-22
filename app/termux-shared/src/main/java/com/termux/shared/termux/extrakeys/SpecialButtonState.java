package com.termux.shared.termux.extrakeys;

import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.List;

/** The {@link Class} that maintains a state of a {@link SpecialButton} */
public class SpecialButtonState {

    /** If special button has been created for the {@link ExtraKeysView}. */
    boolean isCreated = false;
    /** If special button is active. */
    boolean isActive = false;
    /** If special button is locked due to long hold on it and should not be deactivated if its
     * state is read. */
    boolean isLocked = false;

    List<MaterialButton> buttons = new ArrayList<>();

    ExtraKeysView mExtraKeysView;

    /**
     * Initialize a {@link SpecialButtonState} to maintain state of a {@link SpecialButton}.
     *
     * @param extraKeysView The {@link ExtraKeysView} instance in which the {@link SpecialButton}
     *                      is to be registered.
     */
    public SpecialButtonState(ExtraKeysView extraKeysView) {
        mExtraKeysView = extraKeysView;
    }

    /** Set {@link #isCreated}. */
    public void setIsCreated(boolean value) {
        isCreated = value;
    }

    /** Set {@link #isActive}. */
    public void setIsActive(boolean value) {
        isActive = value;
        int activeColor = mExtraKeysView.getButtonActiveTextColor();
        int normalText = mExtraKeysView.getButtonTextColor();
        int tintBg = (activeColor & 0x00FFFFFF) | 0x44000000;
        boolean bgOnly = ExtraKeysView.sActiveBgOnly;
        for (MaterialButton button : buttons) {
            if (value) {
                button.setTextColor(android.content.res.ColorStateList.valueOf(bgOnly ? normalText : activeColor));
                button.setBackgroundColor(bgOnly ? tintBg : mExtraKeysView.getButtonBackgroundColor());
            } else {
                button.setTextColor(android.content.res.ColorStateList.valueOf(normalText));
                button.setBackgroundColor(mExtraKeysView.getButtonBackgroundColor());
            }
            button.invalidate();
        }
    }

    /** Set {@link #isLocked}. */
    public void setIsLocked(boolean value) {
        isLocked = value;
    }

}
