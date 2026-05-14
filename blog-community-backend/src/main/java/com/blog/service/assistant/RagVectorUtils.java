package com.blog.service.assistant;

import java.util.ArrayList;
import java.util.List;

public final class RagVectorUtils {
    private RagVectorUtils() {}

    public static List<Float> l2Normalize(List<Float> v) {
        if (v == null || v.isEmpty()) {
            return v;
        }
        double s = 0;
        for (Float f : v) {
            if (f != null) {
                s += f * f;
            }
        }
        double norm = Math.sqrt(s);
        if (norm < 1e-9) {
            return v;
        }
        List<Float> out = new ArrayList<>(v.size());
        for (Float f : v) {
            out.add((float) (f / norm));
        }
        return out;
    }
}
