package com.itzroma.cayman.util;

import lombok.experimental.UtilityClass;

import java.util.regex.Pattern;

@UtilityClass
public final class Safety {
    private static final Pattern WRITE = Pattern.compile(
            "\\b(apply|create|delete|patch|replace|scale|rollout|cordon|uncordon|drain)\\b",
            Pattern.CASE_INSENSITIVE
    );

    public static boolean requiresConfirmation(String kubectl) {
        return WRITE.matcher(kubectl).find();
    }
}
