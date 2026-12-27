/* SPDX-License-Identifier: GPL-3.0-or-later */
package org.mibsettings.porsche;

import de.audi.tghu.settings.hmi.pgen2high.FontFactory;
import de.esolutions.hmi.widgets.core.layout.GridLayout;
import de.esolutions.hmi.widgets.core.layout.GridLayoutHints;
import de.esolutions.hmi.widgets.pgen2.GeneratedLayoutTemplates;
import de.esolutions.hmi.widgets.pgen2.controllers.IconControllerPGen2;
import de.esolutions.hmi.widgets.pgen2.controllers.LabelControllerPGen2;
import de.esolutions.hmi.widgets.pgen2.menu.MenuItemController;
import de.esolutions.hmi.widgets.pgen2.menu.MenuItemRenderer;
import de.esolutions.hmi.widgets.pgen2.renderers.IconRendererPGen2;
import de.esolutions.hmi.widgets.pgen2.renderers.LabelRendererPGen2;

/**
 * A row of the System list: a title, a second line and an arrow, set up like the factory's own rows there. A tap or a
 * press of the knob goes to the page; no car event is fired.
 */
final class Row extends MenuItemController {
    private final SettingsPage page;
    final int index;
    private final LabelControllerPGen2 title = new LabelControllerPGen2();
    private final LabelControllerPGen2 second = new LabelControllerPGen2();
    private String titleText = "";
    private String secondText = "";

    Row(SettingsPage owner, int number, int terminal, int[] secondLineColors) {
        page = owner;
        index = number;
        LabelRendererPGen2 titleLook = new LabelRendererPGen2(title);
        title.setRenderer(titleLook);
        titleLook.setFonts(FontFactory.getFonts(1, terminal, Hmi.framework));
        LabelRendererPGen2 secondLook = new LabelRendererPGen2(second);
        second.setRenderer(secondLook);
        second.setColorIndices(secondLineColors);
        second.setMaxLines(99);
        secondLook.setAutoWrap(0);
        secondLook.setLineHeight(29);
        IconControllerPGen2 arrow = new IconControllerPGen2();
        IconRendererPGen2 arrowLook = new IconRendererPGen2(arrow);
        arrow.setRenderer(arrowLook);
        arrow.setBitmaps(new int[] {913});
        arrow.setBounds(0, 0, 60, 60);
        arrow.setMirroredInAr(true);
        arrow.setProcessStateChange(2);
        arrow.setSelectionID(0);
        arrowLook.setAlignment(1, 4);
        setRenderer(new MenuItemRenderer(this));
        GridLayout layout = GeneratedLayoutTemplates.createRedesign_ListTwoRow_Sub_DynamicLayout(true);
        layout.setCellConstraints(new GridLayoutHints[] {new GridLayoutHints(0, 0, 0),
                GeneratedLayoutTemplates.createRedesign_ListTwoRow_Sub_Dynamic_Hints_1_0(), new GridLayoutHints(0, 1)},
                new Object[] {title, arrow, second});
        setLayoutManager(layout);
        add(title);
        add(second);
        add(arrow);
    }

    void text(String first, String below) {
        titleText = first;
        secondText = below == null ? "" : below;
        title.setText(titleText);
        second.setText(secondText);
    }

    String title() {
        return titleText;
    }

    String second() {
        return secondText;
    }

    /**
     * Shown or not, by the flag the factory keeps for its fold-out lists; this list has none. The list is not told:
     * it would lay itself out again for every row. SettingsPage.rebuild does that once.
     */
    static void show(MenuItemController row, boolean yes) {
        row.setVisibleByDropDown(yes, false, false);
        row.setCheckedVisibleState(false);
    }

    protected void afterConnected() {
        super.afterConnected();
        page.rowCame();
    }

    protected void onTyped(boolean fire, int selection, int x, int y, int touchX, int touchY) {
        if (shouldHandleInputEvents()) {
            page.pressed(this);
        }
    }

    public void disconnecting() {
        super.disconnecting();
        page.rowLeft();
    }
}
