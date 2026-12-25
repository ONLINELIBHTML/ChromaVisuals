package net.developer.chromavisuals.module.qol;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

public final class QolQaChecks {
    private static Constructor<?> parser;
    private static Method parse;

    public static void main(String[] args) throws ReflectiveOperationException {
        assert MediaKeyRouting.localPlayback(0xB0);
        assert MediaKeyRouting.localPlayback(0xB1);
        assert MediaKeyRouting.localPlayback(0xB3);
        assert !MediaKeyRouting.localPlayback(0xAD);
        assert !MediaKeyRouting.localPlayback(0xAE);
        assert !MediaKeyRouting.localPlayback(0xAF);
        assert !MediaKeyRouting.localPlayback(0);

        // Load the production parser only. Never invoke the module's chat event registration.
        Class<?> type = Class.forName("net.developer.chromavisuals.module.qol.QolPack2Modules$ChatCalculatorModule$Parser");
        parser = type.getDeclaredConstructor(String.class);
        parse = type.getDeclaredMethod("parse");
        parser.setAccessible(true);
        parse.setAccessible(true);
        equals(-4, "-2^2");
        equals(4, "(-2)^2");
        equals(0.25, "2^-2");
        equals(512, "2^3^2");
        equals(-512, "-2^3^2");
        equals(14, "2+3*4");
        equals(20, "(2+3)*4");
        equals(10.5, "sqrt(81)+1,5");
        equals(2, "10%4");
        equals(-6, "2*-3");
        equals(4, "--2^2");
        invalid("2+oops");
        invalid("2^");
        invalid("(");
        System.out.println("ChatCalculator precedence checks passed");
    }

    private static void equals(double expected, String expression) throws ReflectiveOperationException {
        double actual=(double)parse.invoke(parser.newInstance(expression));
        if (!Double.isFinite(actual) || Math.abs(actual - expected) > 1e-9) {
            throw new AssertionError(expression+" expected "+expected+", got "+actual);
        }
    }

    private static void invalid(String expression) throws ReflectiveOperationException {
        try {
            parse.invoke(parser.newInstance(expression));
        } catch (InvocationTargetException error) {
            if (error.getCause() instanceof IllegalArgumentException) return;
            throw error;
        }
        throw new AssertionError("Invalid expression accepted: "+expression);
    }
}
