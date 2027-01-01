package com.qualcomm.robotcore.hardware;
import java.util.*;
public class HardwareMap {
    public static Map<String, HardwareDevice> all = new TreeMap<>();
    @SuppressWarnings("unchecked") public <T> T get(Class<? extends T> c, String n) { return c.isInstance(all.get(n)) ? (T) all.get(n) : null; }
    public SortedSet<String> getAllNames(Class<? extends HardwareDevice> c) { SortedSet<String> s = new TreeSet<>(); for (String n : all.keySet()) if (c.isInstance(all.get(n))) s.add(n); return s; }
}
