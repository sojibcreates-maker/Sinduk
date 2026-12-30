package com.sojib.sinduk;

import org.junit.runner.JUnitCore;
import org.junit.runner.Request;
import org.junit.runner.Result;
import org.junit.runner.notification.Failure;

/** Runs one test method (or the whole class) so each screenshot group gets a fresh JVM. usage: Only <class> [method] */
public class Only {
    public static void main(String[] a) throws Exception {
        Class<?> c = Class.forName(a[0]);
        Request r = a.length > 1 ? Request.method(c, a[1]) : Request.aClass(c);
        Result res = new JUnitCore().run(r);
        for (Failure f : res.getFailures()) { System.out.println("FAIL " + f.getTestHeader()); System.out.println(f.getTrace()); }
        System.out.println((res.wasSuccessful() ? "OK " : "FAILED ") + res.getRunCount() + " tests");
        System.exit(res.wasSuccessful() ? 0 : 1);
    }
}
