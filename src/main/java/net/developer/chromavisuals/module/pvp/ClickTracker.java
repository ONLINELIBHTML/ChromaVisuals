package net.developer.chromavisuals.module.pvp;

import net.minecraft.client.Minecraft;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Подсчёт кликов в секунду по скользящему окну в 1000 мс. Регистрирует
 * клик каждый раз, когда состояние кнопки переходит из "не нажата" в
 * "нажата" (см. вызовы в ChromaVisualsClient#tick), поэтому зажатая кнопка
 * не накручивает CPS бесконечно.
 */
public final class ClickTracker {

    private static final Deque<Long> LEFT_CLICKS = new ArrayDeque<>();
    private static final Deque<Long> RIGHT_CLICKS = new ArrayDeque<>();

    private static boolean leftWasDown = false;
    private static boolean rightWasDown = false;

    private ClickTracker() {
    }

    public static void onTick(boolean leftDown, boolean rightDown) {
        long now = System.currentTimeMillis();

        if (leftDown && !leftWasDown) {
            LEFT_CLICKS.addLast(now);
        }
        if (rightDown && !rightWasDown) {
            RIGHT_CLICKS.addLast(now);
        }

        leftWasDown = leftDown;
        rightWasDown = rightDown;

        prune(LEFT_CLICKS, now);
        prune(RIGHT_CLICKS, now);
    }

    /**
     * Опрашивает состояние кнопок атаки/использования. Вызывается каждый кадр
     * (а не раз в тик), поэтому быстрые клики между тиками не теряются.
     */
    public static void poll() {
        Minecraft mc = Minecraft.getInstance();
        boolean inGame = mc.player != null && mc.screen == null;

        onTick(inGame && mc.options.keyAttack.isDown(), inGame && mc.options.keyUse.isDown());
    }

    private static void prune(Deque<Long> deque, long now) {
        while (!deque.isEmpty() && now - deque.peekFirst() > 1000L) {
            deque.pollFirst();
        }
    }

    public static int leftCps() {
        return LEFT_CLICKS.size();
    }

    public static int rightCps() {
        return RIGHT_CLICKS.size();
    }

    public static int cps() {
        return Math.max(leftCps(), rightCps());
    }
}
