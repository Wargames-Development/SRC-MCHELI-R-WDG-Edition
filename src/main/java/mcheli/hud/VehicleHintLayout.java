package mcheli.hud;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/** Coordinates are in vehicle HUD units, including the converted vanilla player list bounds. */
final class VehicleHintLayout {
    static final int GAP = 6;
    final Section vehicle = new Section();
    final Section weapon = new Section();
    final Section systems = new Section();
    final Section crew = new Section();
    final Section[] sections = {vehicle, weapon, systems, crew};
    double scale;
    int row;

    static final class Section {
        String title;
        final List<String> actions = new ArrayList<>();
        final List<String> keys = new ArrayList<>();
        int width, height;
        double x, y;

        void start(String title) {
            this.title = title;
            actions.clear();
            keys.clear();
        }

        void add(String action, String key) {
            actions.add(action);
            keys.add(key);
        }

        void measure(ToIntFunction<String> measure, int row) {
            width = 0;
            height = 0;
            if (actions.isEmpty()) return;
            width = Math.max(152, Math.min(204, measure.applyAsInt(title) + 2 * GAP));
            for (int i = 0; i < actions.size(); i++) {
                width = Math.max(width, measure.applyAsInt(actions.get(i)) + measure.applyAsInt(keys.get(i)) + 4 * GAP);
            }
            height = (actions.size() + 1) * row + 2 * GAP;
        }
    }

    void fit(int width, int height, int listLeft, int listRight, int listBottom,
             int fontHeight, ToIntFunction<String> measure) {
        row = fontHeight + 3;
        for (Section section : sections) section.measure(measure, row);
        int side = listBottom > 0 ? Math.min(listLeft, width - listRight) : width / 2;
        int below = Math.max(0, listBottom);
        int left = Math.max(vehicle.width, systems.width);
        int right = Math.max(weapon.width, crew.width);
        int tallest = Math.max(vehicle.height + systems.height, weapon.height + crew.height) + GAP;
        // Prefer open space around the sight. A large roster can leave more room below it.
        scale = fitScale(side, height, Math.max(left, right), tallest);
        int top = 0;
        double stacked = fitScale(width, height - below, left + right + GAP, tallest);
        if (stacked > scale) {
            scale = stacked;
            top = below;
        }
        int stripWidth = -GAP, stripHeight = 0;
        for (Section section : sections) {
            if (section.width == 0) continue;
            stripWidth += section.width + GAP;
            stripHeight = Math.max(stripHeight, section.height);
        }
        double strip = fitScale(width, height - below, stripWidth, stripHeight);
        if (strip > scale) {
            scale = strip;
            double x = (width - stripWidth * scale) / 2;
            for (Section section : sections) {
                if (section.width == 0) continue;
                section.x = x;
                section.y = (below + height - stripHeight * scale) / 2;
                x += (section.width + GAP) * scale;
            }
            return;
        }
        double inset = Math.max(GAP, (width - (left + right + 108) * scale) / 2);
        if (listBottom > 0 && top == 0) inset = Math.min(inset, side - Math.max(left, right) * scale - GAP);
        double y = (top + height - tallest * scale) / 2;
        column(vehicle, systems, inset, y, left);
        column(weapon, crew, width - inset - right * scale, y, right);
    }

    private static double fitScale(int width, int height, int contentWidth, int contentHeight) {
        return Math.min(1.0, Math.min((width - 2.0 * GAP) / contentWidth, (height - 2.0 * GAP) / contentHeight));
    }

    private void column(Section first, Section second, double x, double y, int width) {
        first.x = second.x = x;
        first.y = y;
        second.y = y + (first.height + GAP) * scale;
        first.width = second.width = width;
    }
}
