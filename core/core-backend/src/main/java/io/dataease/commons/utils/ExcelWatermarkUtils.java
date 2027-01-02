package io.dataease.commons.utils;
import io.dataease.utils.LogUtil;

import io.dataease.api.permissions.user.vo.UserFormVO;
import io.dataease.i18n.Translator;
import io.dataease.utils.IPUtils;
import io.dataease.visualization.dto.WatermarkContentDTO;
import org.apache.poi.ss.usermodel.*;

import java.awt.Color;
import java.awt.Font;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class ExcelWatermarkUtils {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static final int MAX_TEXT_LENGTH = 100;
    private static final int MIN_IMAGE_SIZE = 1;
    private static final int MAX_IMAGE_WIDTH = 4096;
    private static final int MAX_IMAGE_HEIGHT = 4096;
    private static final Pattern IP_PATTERN = Pattern.compile(
            "^([0-9]{1,3}\\.){3}[0-9]{1,3}$|^([0-9a-fA-F]{0,4}:){2,7}[0-9a-fA-F]{0,4}$");


    public static String transContent(WatermarkContentDTO watermarkContent, UserFormVO userInfo) {
        String content = "";
        switch (watermarkContent.getType()) {
            case "custom" -> content = watermarkContent.getContent();
            case "nickName" -> content = "${nickName}";
            case "ip" -> content = "${ip}";
            case "time" -> content = "${time}";
            default -> content = "${username}";
        }
        String nickName = userInfo.getName().contains("i18n_") ?Translator.get(userInfo.getName()):userInfo.getName();
        String ip = IPUtils.get();
        if (ip == null || !IP_PATTERN.matcher(ip.trim()).matches()) {
            ip = "127.0.0.1";
        }
        content = content.replace("${ip}", ip);
        content = content.replace("${username}", userInfo.getAccount());
        content = content.replace("${nickName}", nickName);
        content = content.replace("${time}", TIME.format(LocalDateTime.now()));
        return content;
    }


    /**
     * 添加水印图片到工作簿并返回图片 ID
     */
    public static int addWatermarkImage(Workbook wb, WatermarkContentDTO watermarkContent, UserFormVO userInfo) {
        byte[] imageBytes = createTextImage(transContent(watermarkContent, userInfo), watermarkContent); // 生成文字水印图片
        return wb.addPicture(imageBytes, Workbook.PICTURE_TYPE_PNG); // 添加到工作簿并返回 ID
    }

    public static void addWatermarkToSheet(Sheet sheet, Integer pictureIdx) {
        // 获取工作表的总列数和行数
        int lastRowNum = sheet.getLastRowNum();
        int totalColumns = 0;
        for (int i = 0; i <= lastRowNum; i++) {
            Row row = sheet.getRow(i);
            if (row != null) {
                totalColumns = Math.max(totalColumns, row.getLastCellNum());
            }
        }

        // 如果没有内容，则假设默认覆盖100行和50列
        if (lastRowNum == 0 && totalColumns == 0) {
            lastRowNum = 100;
            totalColumns = 50;
        }
        addWatermarkToSheet(sheet, pictureIdx, lastRowNum, totalColumns);
    }

    public static void addWatermarkToSheet(Sheet sheet, Integer pictureIdx, int lastRowNum, int totalColumns) {
        Drawing<?> drawing = sheet.createDrawingPatriarch();
        CreationHelper helper = sheet.getWorkbook().getCreationHelper();
        int picCount = 0;
        // 根据总行列数循环绘制水印
        for (int row = 0; row <= lastRowNum; row += 15) { // 每15行绘制一行水印
            for (int col = 0; col <= totalColumns; col += 8) { // 每8列绘制一列水印
                // 创建水印图片位置
                addWater(helper, drawing, picCount++, pictureIdx, col, row, col + 5, row + 10);
            }
        }
    }

    public static void addWater(CreationHelper helper, Drawing<?> drawing, int picCount, int pictureIdx, int col1, int row1, int col2, int row2) {
        ClientAnchor anchor = helper.createClientAnchor();
        // 创建水印图片位置
        anchor.setCol1(col1);       // 水印起始列
        anchor.setRow1(row1);       // 水印起始行
        anchor.setCol2(col2);   // 水印结束列
        anchor.setRow2(row2);  // 水印结束行
        Picture picture = drawing.createPicture(anchor, pictureIdx);
        //picture.resize 作用： 因为Excel 显示图片出现bug 使用同一个pictureIdx时如果图片所以参数都一样只是位置不同的时候
        //会只显示一个 使用picture.resize进行放大倍数的小范围调整可以全部显示
        picture.resize(1 + (0.000001 * picCount));
    }

    private static final int MIN_FONT_SIZE = 12;
    private static final int MAX_FONT_SIZE = 100;
    // 取色器在 rgb 模式下会把 "rgb(217, 203, 203)" / "rgba(217, 203, 203, 0.5)" 原样存进水印配置
    private static final Pattern RGB_COLOR_PATTERN = Pattern.compile(
            "^rgba?\\(\\s*(\\d{1,3})[\\s,]+(\\d{1,3})[\\s,]+(\\d{1,3})[^)]*\\)$", Pattern.CASE_INSENSITIVE);
    private static final Color DEFAULT_WATERMARK_COLOR = new Color(0xDD, 0x10, 0x10);

    public static byte[] createTextImage(String text, WatermarkContentDTO watermarkContent) {
        if (text.length() > MAX_TEXT_LENGTH) {
            text = text.substring(0, MAX_TEXT_LENGTH);
        }
        int fontSize = Math.max(MIN_FONT_SIZE, Math.min(watermarkContent.getWatermark_fontsize(), MAX_FONT_SIZE));
        double radians = Math.toRadians(15);
        // 水印文案可能为空（自定义内容为空、用户昵称为空等），此时按文本长度算出的宽度为 0，
        // BufferedImage 不接受 0 宽高会直接抛 IllegalArgumentException，导致整个 Excel 导出任务失败，
        // 因此宽高统一兜底为最小 1 像素，保证仅生成一张空白水印图。
        int width = Math.max(MIN_IMAGE_SIZE, Math.min(fontSize * text.length(), MAX_IMAGE_WIDTH));
        int height = Math.max(MIN_IMAGE_SIZE, Math.min((int) Math.round(fontSize + width * Math.sin(radians)), MAX_IMAGE_HEIGHT));
        Color baseColor = parseWatermarkColor(watermarkContent.getWatermark_color());

        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2d = image.createGraphics();

        image = g2d.getDeviceConfiguration().createCompatibleImage(width, height, Transparency.TRANSLUCENT);
        g2d.dispose();
        g2d = image.createGraphics();

        // 设置抗锯齿
        g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        // 设置字体
        g2d.setFont(new Font(null, Font.PLAIN, fontSize));
        g2d.setColor(new Color(baseColor.getRed(), baseColor.getGreen(), baseColor.getBlue(), 50)); // 半透明颜色
        g2d.rotate(radians, width / 2.0, height / 2.0); // 旋转文字
        // 绘制文字
        FontMetrics fontMetrics = g2d.getFontMetrics();
        int textWidth = fontMetrics.stringWidth(text);
        int textHeight = fontMetrics.getHeight();
        int x = (width - textWidth) / 2;
        int y = (height + textHeight) / 2 - fontMetrics.getDescent();
        g2d.drawString(text, x, y);

        g2d.dispose();

        // 转为字节数组
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try {
            ImageIO.write(image, "png", baos);
        } catch (IOException e) {
            LogUtil.error(e);
        }
        return baos.toByteArray();
    }

    /**
     * 解析水印颜色配置，支持 #hex 与 rgb()/rgba() 两种写法。
     * Color.decode 只认十六进制，遇到 "rgb(217, 203, 203)" 会抛 NumberFormatException，
     * 让整条 Excel 导出任务失败，所以这里按取色器实际产出的格式先做一次识别。
     */
    private static Color parseWatermarkColor(String colorStr) {
        if (colorStr == null || colorStr.isBlank()) {
            return DEFAULT_WATERMARK_COLOR;
        }
        String value = colorStr.trim();
        Matcher matcher = RGB_COLOR_PATTERN.matcher(value);
        if (matcher.matches()) {
            return new Color(
                    Math.min(255, Integer.parseInt(matcher.group(1))),
                    Math.min(255, Integer.parseInt(matcher.group(2))),
                    Math.min(255, Integer.parseInt(matcher.group(3))));
        }
        try {
            return Color.decode(value);
        } catch (NumberFormatException e) {
            LogUtil.error("Unsupported watermark color: " + value, e);
            return DEFAULT_WATERMARK_COLOR;
        }
    }
}
