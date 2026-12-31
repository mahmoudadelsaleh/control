package com.mas.ricohprint;

/** سجل نصي لكل خطوة، بيتعرض في الشاشة وبيتنسخ للمطور. */
public class Diag {
    private final StringBuilder sb = new StringBuilder();

    public synchronized void add(String line) {
        sb.append(line).append('\n');
    }

    public synchronized void add(String tag, String line) {
        sb.append(tag).append(": ").append(line).append('\n');
    }

    public synchronized String text() {
        return sb.toString();
    }
}
