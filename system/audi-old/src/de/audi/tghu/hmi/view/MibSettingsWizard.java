/* SPDX-License-Identifier: GPL-3.0-or-later */
package de.audi.tghu.hmi.view;

import java.util.List;

/** The main menu's own list of buttons, which it only shows to its package. */
public final class MibSettingsWizard {
    private MibSettingsWizard() {
    }

    /** A copy, without empty places. */
    public static AbstractButtonWidget[] buttons(AbstractWizardWidget wizard) {
        AbstractButtonWidget[] result = new AbstractButtonWidget[wizard.buttonCount];
        System.arraycopy(wizard.buttons, 0, result, 0, result.length);
        return result;
    }

    /** Puts ours in the place of the factory's, with its looks. The place in the list is its place in the layouts. */
    public static void swap(AbstractWizardWidget wizard, ButtonWidget old, ButtonWidget ours) {
        int at = -1;
        for (int i = 0; i < wizard.buttonCount; i++) {
            if (wizard.buttons[i] == old) {
                at = i;
            }
        }
        List children = ((AbstractWidget) wizard).children;
        int child = children.indexOf(old);
        if (at < 0 || child < 0) {
            throw new IllegalStateException("button not in the menu");
        }
        AbstractWidget from = old;
        ours.setMirrorEnabled(true);
        ours.setColors(from.colors);
        ours.setBitmaps(from.bitmapIndices);
        ours.setBitmapsRtl(from.bitmapIndicesRtl);
        ours.setFonts(from.fonts);
        ours.setFunctionID(old.getFunctionID());
        ours.setParent(wizard);
        children.set(child, ours);
        wizard.buttons[at] = ours;
    }
}
