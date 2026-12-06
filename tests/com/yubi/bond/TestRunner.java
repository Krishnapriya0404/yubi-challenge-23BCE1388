package com.yubi.bond;

/** Dependency-free test harness (keeps the build reproducible with zero third-party artifacts). */
public final class TestRunner {
    interface Body { void run() throws Exception; }

    static int passed = 0, failed = 0;

    static void suite(String name) { System.out.println("\n[" + name + "]"); }

    static void test(String name, Body b) {
        try { b.run(); passed++; System.out.println("  PASS  " + name); }
        catch (Throwable t) { failed++; System.out.println("  FAIL  " + name + "  ->  " + t); }
    }

    static void near(double expected, double actual, double tol, String msg) {
        if (!(Math.abs(expected - actual) <= tol))
            throw new AssertionError(msg + ": expected " + expected + " but got " + actual + " (tol " + tol + ")");
    }

    static void check(boolean cond, String msg) { if (!cond) throw new AssertionError(msg); }

    static void rejects(Body b, String msg) {
        try { b.run(); }
        catch (IllegalArgumentException | ArithmeticException expected) { return; }
        catch (Exception other) { throw new AssertionError(msg + ": wrong exception " + other); }
        throw new AssertionError(msg + ": expected rejection but call succeeded");
    }

    public static void main(String[] args) {
        DayCountScheduleTests.run();
        ReferenceTests.run();
        InvariantTests.run();
        EdgeCaseTests.run();
        ElasticityCurveTests.run();
        System.out.printf("%n%d passed, %d failed%n", passed, failed);
        System.exit(failed == 0 ? 0 : 1);
    }
}
