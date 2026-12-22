package com.shopstream.store.search;

import com.shopstream.store.common.ProviderException;

public final class Vectors {
    private Vectors() {}

    public static float[] normalized(float[] vector) {
        if (vector == null || vector.length == 0) throw new ProviderException("Empty vector.");
        double sum = 0;
        for (float value : vector) {
            if (!Float.isFinite(value)) throw new ProviderException("Invalid vector value.");
            sum += (double) value * value;
        }
        if (sum == 0) throw new ProviderException("Zero-length vector.");
        double magnitude = Math.sqrt(sum);
        float[] normalized = new float[vector.length];
        for (int i = 0; i < vector.length; i++) normalized[i] = (float) (vector[i] / magnitude);
        return normalized;
    }

    public static double cosine(float[] normalizedA, float[] normalizedB) {
        if (normalizedA.length != normalizedB.length) throw new ProviderException("Embedding dimensions differ.");
        double dot = 0;
        for (int i = 0; i < normalizedA.length; i++) dot += (double) normalizedA[i] * normalizedB[i];
        return Math.max(-1, Math.min(1, dot));
    }
}
