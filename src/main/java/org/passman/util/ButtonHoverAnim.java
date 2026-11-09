package org.passman.util;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.scene.control.Button;
import javafx.scene.paint.Color;
import javafx.util.Duration;

import java.util.HashMap;
import java.util.Map;

public class ButtonHoverAnim {
    private static final int FRAMES = 30;
    private static final long DURATION_MS = 400;
    private static final Map<Button, Timeline> TIMELINES = new HashMap<>();

    public static void install(Button button, String normalHex, String hoverHex) {
        Color normal = Color.web(normalHex);
        Color hover = Color.web(hoverHex);

        button.hoverProperty().addListener((obs, was, now) -> {
            Timeline old = TIMELINES.get(button);
            if (old != null) old.stop();

            Color from = now ? normal : hover;
            Color to   = now ? hover  : normal;

            Timeline tl = new Timeline();
            for (int i = 0; i <= FRAMES; i++) {
                double frac = (double) i / FRAMES;
                Color c = from.interpolate(to, frac);
                Duration d = Duration.millis(DURATION_MS * frac);
                tl.getKeyFrames().add(new KeyFrame(d, e ->
                        button.setStyle("-fx-background-color: " + toRgb(c) + ";")
                ));
            }
            tl.play();
            TIMELINES.put(button, tl);
        });
    }

    private static String toRgb(Color c) {
        return String.format("rgb(%d,%d,%d)",
                Math.round(c.getRed() * 255),
                Math.round(c.getGreen() * 255),
                Math.round(c.getBlue() * 255));
    }
}
