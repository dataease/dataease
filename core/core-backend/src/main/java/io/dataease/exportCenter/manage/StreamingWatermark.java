package io.dataease.exportCenter.manage;

import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.util.Units;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.BufferedWriter;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/** Only for new, fixed-height detail sheets without any other drawings. */
final class StreamingWatermark {
    private static final int ROW_STEP = 15;
    private static final int COLUMN_STEP = 8;
    private static final int PIXEL_STEP = ROW_STEP * 20; // 15 pt at 96 dpi
    private final BufferedImage mark;
    private final int groupSize;
    private final Map<Integer, Integer> pictures = new HashMap<>();
    private final Map<String, Drawing> drawings = new HashMap<>();

    StreamingWatermark(byte[] png) throws IOException {
        mark = ImageIO.read(new ByteArrayInputStream(png));
        if (mark == null) {
            throw new IOException("Invalid Excel watermark");
        }
        groupSize = mark.getHeight() > PIXEL_STEP ? 1 : 1 + (4096 - mark.getHeight()) / PIXEL_STEP;
    }

    private int picture(XSSFWorkbook book, int repeats) throws IOException {
        Integer index = pictures.get(repeats);
        if (index != null) {
            return index;
        }
        // A bounded vertical strip keeps the original positions without a POI object per mark.
        BufferedImage strip = new BufferedImage(mark.getWidth(), height(repeats), BufferedImage.TYPE_INT_ARGB);
        var graphics = strip.createGraphics();
        try {
            for (int i = 0; i < repeats; i++) {
                graphics.drawImage(mark, 0, i * PIXEL_STEP, null);
            }
        } finally {
            graphics.dispose();
        }
        var bytes = new ByteArrayOutputStream();
        if (!ImageIO.write(strip, "png", bytes)) {
            throw new IOException("Cannot encode Excel watermark");
        }
        index = book.addPicture(bytes.toByteArray(), Workbook.PICTURE_TYPE_PNG);
        pictures.put(repeats, index);
        return index;
    }

    private int height(int repeats) {
        return mark.getHeight() + PIXEL_STEP * (repeats - 1);
    }

    private record Drawing(int marks, int columns, Map<Integer, String> references) {
    }

    void prepare(XSSFSheet sheet, int rows, int columns) throws IOException {
        var book = sheet.getWorkbook();
        sheet.setDefaultRowHeightInPoints(15);
        book.setPrintArea(book.getSheetIndex(sheet), 0, columns - 1, 0, rows);
        var drawing = sheet.createDrawingPatriarch();
        int marks = rows / ROW_STEP + 1;
        var references = new HashMap<Integer, String>();
        // Let POI assign media names, content types and relationships for the full and final strips.
        for (int repeats : new int[]{Math.min(marks, groupSize), marks % groupSize}) {
            if (repeats > 0 && !references.containsKey(repeats)) {
                var anchor = book.getCreationHelper().createClientAnchor();
                var pic = drawing.createPicture(anchor, picture(book, repeats));
                references.put(repeats, pic.getCTPicture().getBlipFill().getBlip().getEmbed());
            }
        }
        String path = drawing.getPackagePart().getPartName().getName().substring(1);
        drawings.put(path, new Drawing(marks, columns, references));
    }

    boolean contains(String name) {
        return drawings.containsKey(name);
    }

    boolean complete() {
        return drawings.isEmpty();
    }

    void writeDrawing(ZipArchiveOutputStream out, String entry, Runnable check) throws IOException {
        Drawing drawing = drawings.remove(entry);
        var xml = new BufferedWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8), 65536);
        xml.write("""
                <xdr:wsDr xmlns:xdr="http://schemas.openxmlformats.org/drawingml/2006/spreadsheetDrawing"
                  xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"
                  xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
                """);
        int id = 0;
        for (int i = 0; i < drawing.marks(); i += groupSize) {
            int repeats = Math.min(groupSize, drawing.marks() - i);
            String ref = drawing.references().get(repeats);
            for (int col = 0; col <= drawing.columns() && col < 16384; col += COLUMN_STEP) {
                if ((id++ & 255) == 0) {
                    check.run();
                }
                // Vary the extent by a fraction of a pixel as in ExcelWatermarkUtils.addWater.
                long width = (long) mark.getWidth() * Units.EMU_PER_PIXEL + id % 9000;
                long height = (long) height(repeats) * Units.EMU_PER_PIXEL + id / 9000;
                xml.write("<xdr:oneCellAnchor><xdr:from><xdr:col>" + col + "</xdr:col><xdr:colOff>0</xdr:colOff>"
                        + "<xdr:row>" + i * ROW_STEP + "</xdr:row><xdr:rowOff>0</xdr:rowOff></xdr:from>"
                        + "<xdr:ext cx=\"" + width + "\" cy=\"" + height + "\"/>"
                        + "<xdr:pic><xdr:nvPicPr><xdr:cNvPr id=\"" + id + "\" name=\"Watermark " + id + "\"/>"
                        + "<xdr:cNvPicPr><a:picLocks noChangeAspect=\"1\"/></xdr:cNvPicPr></xdr:nvPicPr>"
                        + "<xdr:blipFill><a:blip r:embed=\"" + ref + "\"/><a:stretch><a:fillRect/></a:stretch></xdr:blipFill>"
                        + "<xdr:spPr><a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom></xdr:spPr>"
                        + "</xdr:pic><xdr:clientData/></xdr:oneCellAnchor>");
            }
        }
        xml.write("</xdr:wsDr>");
        xml.flush();
    }
}
