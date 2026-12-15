package io.dataease.visualization.manage;

import io.dataease.exception.DEException;
import io.dataease.exception.ErrorCategory;
import io.dataease.result.ResultCode;
import io.dataease.utils.ImageContentGuard;

import java.util.Base64;

/** Only pass a localized resource label, never an unchecked URI or a decoder message. */
public final class ImageImportValidation {
    private ImageImportValidation() { }

    public static byte[] decode(String label, String encoded) {
        if (encoded == null || encoded.isEmpty()) {
            throw invalid("i18n_import_image_empty", label);
        }
        if (encoded.length() > ImageContentGuard.maxEncodedLength()) {
            throw invalid("i18n_import_image_size", label, ImageContentGuard.maxFileSizeMb());
        }
        byte[] content;
        try {
            content = Base64.getDecoder().decode(encoded);
        } catch (IllegalArgumentException e) {
            throw invalid("i18n_import_image_base64", label);
        }
        // Base64 padding can hide up to two excess bytes.
        if (content.length > ImageContentGuard.maxBytes()) {
            throw invalid("i18n_import_image_size", label, ImageContentGuard.maxFileSizeMb());
        }
        return content;
    }

    public static void validate(String label, String fileName, byte[] content, boolean material) {
        if (!ImageContentGuard.allowedExtension(fileName)) {
            throw invalid("i18n_import_image_format", label);
        }
        try {
            if (material) {
                ImageContentGuard.validateMaterial(fileName, content);
            } else {
                ImageContentGuard.validate(fileName, content);
            }
        } catch (ImageContentGuard.InvalidImage e) {
            throw switch (e.reason()) {
                case FORMAT_MISMATCH -> invalid("i18n_import_image_mismatch", label);
                case PIXELS -> invalid("i18n_import_image_pixels", label, e.actual(), e.limit());
                case FRAMES -> invalid("i18n_import_image_frames", label, e.actual(), e.limit());
                case ANIMATED_PIXELS -> invalid("i18n_import_image_animation_pixels", label, e.limit());
                case SVG_COMPLEXITY -> invalid("i18n_import_svg_complex", label);
                case SVG_UNSAFE -> invalid("i18n_import_svg_unsafe", label);
            };
        } catch (Exception e) {
            throw invalid("i18n_import_image_corrupt", label);
        }
    }

    public static DEException invalid(String key, Object... args) {
        return DEException.of(ErrorCategory.VALIDATION, key, args);
    }

    // Preserve the original business code for clients without the new error contract.
    public static DEException staticResourceError(String key, Object... args) {
        return invalid(key, args).setCode(ResultCode.SYSTEM_INNER_ERROR.code());
    }
}
