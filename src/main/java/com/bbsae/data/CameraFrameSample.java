package com.bbsae.data;

public record CameraFrameSample(
        int frameIndex,
        double timeSeconds,
        double x,
        double y,
        double z,
        float yaw,
        float pitch,
        float roll,
        double verticalFov
) {}
