package io.dataease.visualization.manage;

import io.dataease.api.material.vo.MaterialBundle;
import io.dataease.api.material.vo.MaterialBundleEntry;
import io.dataease.exception.DEException;
import io.dataease.exception.ErrorCategory;
import io.dataease.i18n.Translator;
import io.dataease.utils.LogUtil;
import io.dataease.utils.MaterialDocuments;
import io.dataease.utils.StaticResourceUtils;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static io.dataease.constant.StaticResourceConstants.UPLOAD_URL_PREFIX;
import static io.dataease.constant.StaticResourceConstants.WORK_DIR;
import static io.dataease.visualization.manage.ImageImportValidation.invalid;
import static java.nio.file.LinkOption.NOFOLLOW_LINKS;
import static java.nio.file.StandardOpenOption.CREATE_NEW;
import static java.nio.file.StandardOpenOption.WRITE;

@Component
public class ImportedImageManage {
    private static final int MAX_FILES = 200;
    private static final int MAX_TOTAL_MB = 200;
    private static final String PACKAGE_REFERENCE_PREFIX = "material-file://";
    private static final Pattern PACKAGE_REFERENCE = Pattern.compile(Pattern.quote(PACKAGE_REFERENCE_PREFIX) + "[1-9][0-9]{0,2}");
    private static final Set<String> FORMATS = Set.of("png", "jpg", "jpeg", "gif", "svg");

    private Path directory = Path.of(WORK_DIR);

    public void validate(MaterialBundle bundle) {
        decode(bundle, Set.of());
    }

    public void validatePreview(MaterialBundle bundle, String style, String components) {
        validate(bundle);
        if (!images(style, components).equals(bundle.getFiles().stream()
                .map(MaterialBundleEntry::getReference).collect(Collectors.toSet()))) {
            throw invalid("i18n_import_bundle_references");
        }
    }

    public Set<String> imageReferences(String style, String components) {
        return images(style, components).stream()
                .filter(image -> image.startsWith(PACKAGE_REFERENCE_PREFIX)).collect(Collectors.toSet());
    }

    private Set<String> images(String style, String components) {
        try {
            return MaterialDocuments.images(style, components);
        } catch (IllegalArgumentException e) {
            throw invalid("i18n_import_bundle_references");
        }
    }

    public Map<String, String> restore(MaterialBundle bundle, Set<String> imageReferences) {
        List<ImportedImage> images = decode(bundle, imageReferences);
        if (images.isEmpty()) {
            return Map.of();
        }

        List<Path> written = new ArrayList<>();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) {
                    deleteFiles(written);
                }
            }
        });

        Map<String, String> mapping = new LinkedHashMap<>();
        String label = images.getFirst().label();
        try {
            Files.createDirectories(directory);
            for (ImportedImage image : images) {
                label = image.label();
                String name = UUID.randomUUID() + "." + image.format();
                Path file = StaticResourceUtils.resolveResourcePath(directory, name);
                try (var output = Files.newOutputStream(file, CREATE_NEW, WRITE, NOFOLLOW_LINKS)) {
                    written.add(file);
                    output.write(image.content());
                }
                mapping.put(image.reference(), "/" + UPLOAD_URL_PREFIX + "/" + name);
            }
        } catch (IOException e) {
            deleteFiles(written);
            throw DEException.of(ErrorCategory.INTERNAL, "i18n_import_image_write", label).causedBy(e);
        }
        return mapping;
    }

    private List<ImportedImage> decode(MaterialBundle bundle, Set<String> selected) {
        if (bundle == null || bundle.getVersion() != 1 || bundle.getFiles() == null) {
            throw invalid("i18n_import_bundle_invalid");
        }
        if (bundle.getFiles().size() > MAX_FILES) {
            throw invalid("i18n_import_bundle_count", MAX_FILES);
        }
        List<ImportedImage> images = new ArrayList<>();
        Set<String> references = new HashSet<>();
        long total = 0;
        int index = 0;
        for (MaterialBundleEntry entry : bundle.getFiles()) {
            index++;
            if (entry == null || entry.getReference() == null
                    || !PACKAGE_REFERENCE.matcher(entry.getReference()).matches()) {
                throw invalid("i18n_import_material_reference", index);
            }
            if (!references.add(entry.getReference())) {
                throw invalid("i18n_import_material_duplicate", index);
            }
            if (!validName(entry.getName())) {
                throw invalid("i18n_import_material_name", index);
            }
            String label = entry.getName().matches("[\\p{L}\\p{N} ._()-]{1,100}")
                    ? Translator.get("i18n_import_material_named", index, entry.getName())
                    : Translator.get("i18n_import_material_label", index);
            String format = entry.getFormat() == null ? "" : entry.getFormat().toLowerCase(Locale.ROOT);
            if (!FORMATS.contains(format)) {
                throw invalid("i18n_import_image_format", label);
            }
            if ("jpeg".equals(format)) {
                format = "jpg";
            }
            byte[] content = ImageImportValidation.decode(label, entry.getContent());
            total += content.length;
            if (total > MAX_TOTAL_MB * 1024L * 1024) {
                throw invalid("i18n_import_bundle_total", label, MAX_TOTAL_MB);
            }
            ImageImportValidation.validate(label, "image." + format, content, true);
            if (selected.contains(entry.getReference())) {
                images.add(new ImportedImage(entry.getReference(), format, content, label));
            }
        }
        if (!references.containsAll(selected)) {
            throw invalid("i18n_import_bundle_references");
        }
        return images;
    }

    private boolean validName(String name) {
        return name != null && !name.isBlank() && name.length() <= 255
                && name.chars().noneMatch(Character::isISOControl)
                && !name.contains("/") && !name.contains("\\") && !name.contains("..");
    }

    private void deleteFiles(List<Path> files) {
        for (Path file : files) {
            try {
                Files.deleteIfExists(file);
            } catch (IOException e) {
                LogUtil.error("Failed to remove an imported image after rollback", e);
            }
        }
    }

    private record ImportedImage(String reference, String format, byte[] content, String label) { }
}
