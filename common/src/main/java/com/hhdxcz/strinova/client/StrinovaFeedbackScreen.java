package com.hhdxcz.strinova.client;

import com.hhdxcz.strinova.client.hud.StrinovaHudConfig;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * 游戏内 Bug 反馈界面。
 *
 * <p>三个页签：提交反馈（标题/描述/复现步骤/期望结果/联系方式，通过 Formspree 发出）、
 * 提交记录（本地保存的提交历史，可查看详情、重试失败记录、删除/清空）、
 * 设置（Formspree 地址、是否自动附带系统信息、打开 Formspree 网站）。</p>
 *
 * <p>界面使用 960×540 设计分辨率（{@link StrinovaScaledScreen}），任何 GUI 缩放下布局一致。</p>
 */
public class StrinovaFeedbackScreen extends StrinovaScaledScreen {

    private static final String[] TYPES = {"bug", "suggestion", "other"};
    private static final String[] TYPE_KEYS = {
            "config.strinova.feedback.type.bug",
            "config.strinova.feedback.type.suggestion",
            "config.strinova.feedback.type.other"
    };

    private static final int ROW_HEIGHT = 20;
    private static final int FIELD_STEP = 30;
    private static final int LABEL_WIDTH = 92;
    private static final int LIST_ROW_HEIGHT = 22;
    private static final int LIST_WIDTH = 330;

    private static final int COLOR_OK = 0xFF4ADE80;
    private static final int COLOR_ERR = 0xFFFF6B6B;
    private static final int COLOR_WARN = 0xFFF0B34A;
    private static final int COLOR_MUTED = 0xFF9AA4B2;
    private static final int COLOR_TEXT = 0xFFE0E0E0;
    private static final int COLOR_WHITE = 0xFFFFFFFF;

    private static final DateTimeFormatter NEW_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter OLD_TIME = DateTimeFormatter.ofPattern("MM-dd HH:mm");

    private final Screen parent;
    private final List<Button> tabButtons = new ArrayList<>();
    private final List<int[]> tabRects = new ArrayList<>();

    private int tab;
    private int selectedType;
    private boolean submitting;

    private int panelLeft;
    private int panelTop;
    private int panelRight;
    private int panelBottom;
    private int contentTop;
    private int contentBottom;
    private int labelX;
    private int fieldX;
    private int fieldWidth;

    private int listLeft;
    private int listRight;
    private int recordsTop;
    private int recordsBottom;

    private Button typeButton;
    private EditBox titleBox;
    private EditBox descBox;
    private EditBox stepsBox;
    private EditBox expectedBox;
    private EditBox contactBox;
    private Button submitButton;
    private String submitStatus = "";
    private int submitStatusColor = COLOR_MUTED;

    private int page;
    private int selectedRecord = -1;
    private Button prevButton;
    private Button nextButton;
    private Button deleteButton;
    private Button clearButton;
    private Button resubmitButton;
    private String recordStatus = "";
    private int recordStatusColor = COLOR_MUTED;

    private EditBox endpointBox;
    private Button saveEndpointButton;
    private Button toggleInfoButton;
    private Button openSiteButton;
    private String settingsStatus = "";
    private int settingsStatusColor = COLOR_MUTED;

    public StrinovaFeedbackScreen(Screen parent) {
        super(Component.translatable("config.strinova.feedback.title"));
        this.parent = parent;
    }

    // ==================== 初始化 ====================⁠​‌​​​‍​‌​​‍​​​‍‍‌‍​​‌‍‌‌​‌‌‌‌‌​‍​‌‌‍​‍‍‍‍​​​‌‍‌‍​​‌‌‌​‌​​​‍‌​‍‍​‍​​​‌‌‌‌‌​​​‌‍​​​​​‍​‍‌​​‍​‍‌‌‌‌​‍​‍‍‍​‌​‍‌​​‍​‌‍​​‌‍‍‍‍​​​‌‌‍​‌‍‍‍‌⁡

    @Override
    protected void init() {
        this.beginDesignSpace();
        this.clearWidgets();
        this.tabButtons.clear();
        this.tabRects.clear();

        this.panelLeft = 28;
        this.panelTop = 18;
        this.panelRight = this.width - 28;
        this.panelBottom = this.height - 24;
        this.contentTop = this.panelTop + 64;
        this.contentBottom = this.panelBottom - 44;
        this.labelX = this.panelLeft + 24;
        this.fieldX = this.labelX + LABEL_WIDTH;
        this.fieldWidth = this.panelRight - 24 - this.fieldX;

        this.listLeft = this.panelLeft + 14;
        this.listRight = this.listLeft + LIST_WIDTH;
        this.recordsTop = this.contentTop;
        this.recordsBottom = this.contentBottom - 18;

        // 页签
        String[] tabKeys = {
                "config.strinova.feedback.tab.submit",
                "config.strinova.feedback.tab.records",
                "config.strinova.feedback.tab.settings"
        };
        int tabX = this.panelLeft + 14;
        int tabY = this.panelTop + 32;
        for (int index = 0; index < tabKeys.length; index++) {
            final int targetTab = index;
            Button button = Button.builder(Component.translatable(tabKeys[index]),
                            b -> this.switchTab(targetTab))
                    .bounds(tabX, tabY, 104, 22)
                    .build();
            this.addRenderableWidget(button);
            this.tabButtons.add(button);
            this.tabRects.add(new int[]{tabX, tabY, 104, 22});
            tabX += 110;
        }

        // 提交页
        this.typeButton = this.addButton(this.fieldX, this.rowY(0), 150, this.typeButtonLabel(), this::cycleType);
        this.titleBox = this.addBox(this.fieldX, this.rowY(1), this.fieldWidth, 80,
                Component.translatable("config.strinova.feedback.hint.title"));
        this.descBox = this.addBox(this.fieldX, this.rowY(2), this.fieldWidth, 400,
                Component.translatable("config.strinova.feedback.hint.description"));
        this.stepsBox = this.addBox(this.fieldX, this.rowY(3), this.fieldWidth, 400,
                Component.translatable("config.strinova.feedback.hint.steps"));
        this.expectedBox = this.addBox(this.fieldX, this.rowY(4), this.fieldWidth, 200,
                Component.translatable("config.strinova.feedback.hint.expected"));
        this.contactBox = this.addBox(this.fieldX, this.rowY(5), this.fieldWidth, 120,
                Component.translatable("config.strinova.feedback.hint.contact"));
        this.submitButton = this.addButton(this.panelRight - 24 - 140, this.contentBottom - 24, 140,
                Component.translatable("config.strinova.feedback.submit"), this::onSubmit);

        // 记录页
        int footerY = this.panelBottom - 32;
        this.prevButton = this.addButton(this.panelLeft + 14, footerY, 70,
                Component.translatable("config.strinova.feedback.prev"), this::pagePrevious);
        this.nextButton = this.addButton(this.panelLeft + 90, footerY, 70,
                Component.translatable("config.strinova.feedback.next"), this::pageNext);
        this.deleteButton = this.addButton(this.panelLeft + 174, footerY, 84,
                Component.translatable("config.strinova.feedback.delete"), this::deleteSelected);
        this.clearButton = this.addButton(this.panelLeft + 264, footerY, 84,
                Component.translatable("config.strinova.feedback.clear"), this::clearAll);
        this.resubmitButton = this.addButton(this.panelLeft + 354, footerY, 84,
                Component.translatable("config.strinova.feedback.resubmit"), this::resubmitSelected);

        // 设置页
        int endpointWidth = this.panelRight - 24 - 110 - 8 - (this.panelLeft + 24);
        this.endpointBox = this.addBox(this.panelLeft + 24, this.contentTop + 16,
                endpointWidth, 300, Component.translatable("config.strinova.feedback.endpoint_hint"));
        this.endpointBox.setValue(StrinovaFeedback.effectiveEndpoint());
        this.saveEndpointButton = this.addButton(this.panelRight - 24 - 110, this.contentTop + 16, 110,
                Component.translatable("config.strinova.feedback.save"), this::saveEndpoint);
        this.toggleInfoButton = this.addButton(this.panelLeft + 24, this.contentTop + 64, 230,
                this.infoToggleLabel(), this::toggleIncludeInfo);
        this.openSiteButton = this.addButton(this.panelLeft + 262, this.contentTop + 64, 170,
                Component.translatable("config.strinova.feedback.open_site"), this::openFormspreeSite);

        this.refreshTab();
    }

    /** 设置页/提交页的输入框宽度需要跟随界面宽度。 */
    private int rowY(int row) {
        return this.contentTop + 4 + row * FIELD_STEP;
    }

    private int rowsPerPage() {
        return Math.max(1, (this.recordsBottom - this.recordsTop) / LIST_ROW_HEIGHT);
    }

    private Button addButton(int x, int y, int width, Component message, Runnable action) {
        Button button = Button.builder(message, b -> action.run()).bounds(x, y, width, ROW_HEIGHT).build();
        this.addRenderableWidget(button);
        return button;
    }

    private EditBox addBox(int x, int y, int width, int maxLength, Component hint) {
        EditBox box = new EditBox(this.font, x, y, width, ROW_HEIGHT, Component.empty());
        box.setMaxLength(maxLength);
        box.setHint(hint);
        this.addRenderableWidget(box);
        return box;
    }

    private void switchTab(int newTab) {
        if (newTab == 1) {
            this.page = 0;
            if (this.selectedRecord < 0) {
                this.selectedRecord = 0;
            }
        }
        if (newTab == 2) {
            this.endpointBox.setValue(StrinovaFeedback.effectiveEndpoint());
            this.settingsStatus = "";
        }
        this.tab = newTab;
        this.setFocused(null);
        this.refreshTab();
    }

    private void refreshTab() {
        boolean submit = this.tab == 0;
        boolean records = this.tab == 1;
        boolean settings = this.tab == 2;
        show(this.typeButton, submit);
        show(this.titleBox, submit);
        show(this.descBox, submit);
        show(this.stepsBox, submit);
        show(this.expectedBox, submit);
        show(this.contactBox, submit);
        show(this.submitButton, submit);
        if (this.submitButton != null) {
            this.submitButton.active = submit && !this.submitting;
        }
        show(this.prevButton, records);
        show(this.nextButton, records);
        show(this.deleteButton, records);
        show(this.clearButton, records);
        show(this.resubmitButton, records);
        show(this.endpointBox, settings);
        show(this.saveEndpointButton, settings);
        show(this.toggleInfoButton, settings);
        show(this.openSiteButton, settings);
        if (this.toggleInfoButton != null) {
            this.toggleInfoButton.setMessage(this.infoToggleLabel());
        }
        if (records) {
            this.refreshRecords();
        }
    }

    private static void show(AbstractWidget widget, boolean visible) {
        if (widget == null) {
            return;
        }
        widget.visible = visible;
        widget.active = visible;
    }

    // ==================== 渲染 ====================

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.pushDesignSpace(graphics);
        mouseX = this.uiMouseX(mouseX);
        mouseY = this.uiMouseY(mouseY);
        this.renderBackground(graphics);

        graphics.fill(this.panelLeft, this.panelTop, this.panelRight, this.panelBottom, 0xD0101014);
        graphics.fill(this.panelLeft, this.panelTop, this.panelRight, this.panelTop + 1, 0x40FFFFFF);
        graphics.fill(this.panelLeft, this.panelBottom - 1, this.panelRight, this.panelBottom, 0x40FFFFFF);
        graphics.drawCenteredString(this.font, this.title,
                (this.panelLeft + this.panelRight) / 2, this.panelTop + 11, COLOR_WHITE);
        this.drawTabHighlight(graphics);

        if (this.tab == 0) {
            this.drawSubmit(graphics);
        } else if (this.tab == 1) {
            this.drawRecords(graphics);
        } else {
            this.drawSettings(graphics);
        }

        super.render(graphics, mouseX, mouseY, partialTick);
        this.popDesignSpace(graphics);
    }

    private void drawTabHighlight(GuiGraphics graphics) {
        int selected = Math.max(0, Math.min(this.tabRects.size() - 1, this.tab));
        if (selected >= this.tabRects.size()) {
            return;
        }
        int[] rect = this.tabRects.get(selected);
        graphics.fill(rect[0] - 2, rect[1] - 2, rect[0] + rect[2] + 2, rect[1] + rect[3] + 2, 0x45FFFFFF);
        graphics.fill(rect[0] - 2, rect[1] - 2, rect[0] - 1, rect[1] + rect[3] + 2, 0xFFD24A55);
    }

    private void drawSubmit(GuiGraphics graphics) {
        String[] labels = {
                "config.strinova.feedback.label.type",
                "config.strinova.feedback.label.title",
                "config.strinova.feedback.label.description",
                "config.strinova.feedback.label.steps",
                "config.strinova.feedback.label.expected",
                "config.strinova.feedback.label.contact"
        };
        for (int row = 0; row < labels.length; row++) {
            graphics.drawString(this.font, Component.translatable(labels[row]).getString(),
                    this.labelX, this.rowY(row) + 6, COLOR_TEXT, false);
        }

        // 自动附带信息
        int infoY = this.rowY(6);
        boolean include = StrinovaHudConfig.get().feedbackIncludeSystemInfo;
        String info = include
                ? Component.translatable("config.strinova.feedback.auto_info").getString()
                + StrinovaFeedback.environmentSummary()
                : Component.translatable("config.strinova.feedback.auto_info").getString()
                + Component.translatable("config.strinova.feedback.auto_info.off").getString();
        int infoWidth = this.panelRight - 24 - this.labelX;
        List<FormattedCharSequence> infoLines = this.font.split(Component.literal(info), infoWidth);
        int y = infoY;
        for (FormattedCharSequence line : infoLines) {
            graphics.drawString(this.font, line, this.labelX, y, COLOR_MUTED, false);
            y += 10;
        }

        // 隐私提示 + 本地记录提示
        int hintY = this.contentBottom - 34;
        graphics.drawString(this.font, Component.translatable("config.strinova.feedback.privacy").getString(),
                this.labelX, hintY, 0x8A8A8A, false);
        graphics.drawString(this.font, Component.translatable("config.strinova.feedback.full_records_hint").getString(),
                this.labelX, hintY - 12, 0x8A8A8A, false);

        if (!this.submitStatus.isEmpty()) {
            graphics.drawString(this.font, this.submitStatus, this.labelX,
                    this.contentBottom - 24 + 6, this.submitStatusColor, false);
        }
    }

    private void drawRecords(GuiGraphics graphics) {
        List<StrinovaHudConfig.FeedbackRecord> records = this.records();
        int pageCount = this.pageCount(records.size());

        graphics.fill(this.listLeft, this.recordsTop, this.listRight - 4, this.recordsBottom, 0x40101014);
        graphics.fill(this.listRight + 8, this.recordsTop, this.panelRight - 14, this.recordsBottom, 0x30101014);

        if (records.isEmpty()) {
            graphics.drawCenteredString(this.font,
                    Component.translatable("config.strinova.feedback.records_empty"),
                    (this.listLeft + this.listRight) / 2, this.recordsTop + 30, COLOR_MUTED);
            graphics.drawCenteredString(this.font,
                    Component.translatable("config.strinova.feedback.records_empty_hint"),
                    (this.listLeft + this.listRight) / 2, this.recordsTop + 44, 0x777777);
        } else {
            int perPage = this.rowsPerPage();
            for (int row = 0; row < perPage; row++) {
                int index = this.page * perPage + row;
                if (index >= records.size()) {
                    break;
                }
                StrinovaHudConfig.FeedbackRecord record = records.get(index);
                int y = this.recordsTop + row * LIST_ROW_HEIGHT;
                boolean selected = index == this.selectedRecord;
                if (selected) {
                    graphics.fill(this.listLeft + 2, y + 1, this.listRight - 8, y + LIST_ROW_HEIGHT - 1, 0x50FFFFFF);
                }
                int statusColor = record.success ? COLOR_OK : COLOR_ERR;
                graphics.fill(this.listLeft + 8, y + 8, this.listLeft + 14, y + 14, statusColor);
                String time = this.formatRecordTime(record.time);
                graphics.drawString(this.font, time, this.listLeft + 20, y + 6, COLOR_MUTED, false);
                int titleMax = this.listRight - 18 - (this.listLeft + 20 + this.font.width(time) + 8);
                String title = record.title == null || record.title.isBlank() ? "（无标题）" : record.title;
                String shown = this.font.plainSubstrByWidth(title, Math.max(20, titleMax));
                graphics.drawString(this.font, shown, this.listLeft + 20 + this.font.width(time) + 8,
                        y + 6, selected ? COLOR_WHITE : COLOR_TEXT, false);
            }
            // 详情
            int detailIndex = this.selectedRecord;
            if (detailIndex >= 0 && detailIndex < records.size()) {
                this.drawRecordDetail(graphics, records.get(detailIndex));
            } else {
                graphics.drawString(this.font,
                        Component.translatable("config.strinova.feedback.records_select").getString(),
                        this.listRight + 20, this.recordsTop + 8, COLOR_MUTED, false);
            }
        }

        int footerY = this.panelBottom - 32;
        String pageFormat = Component.translatable("config.strinova.feedback.page_format").getString();
        String pageText = String.format(pageFormat, this.page + 1, pageCount, records.size());
        graphics.drawString(this.font, pageText, this.panelRight - 14 - this.font.width(pageText),
                footerY + 6, COLOR_MUTED, false);
        if (!this.recordStatus.isEmpty()) {
            graphics.drawString(this.font, this.recordStatus, this.panelLeft + 14, this.contentBottom - 2,
                    this.recordStatusColor, false);
        }
    }

    private void drawRecordDetail(GuiGraphics graphics, StrinovaHudConfig.FeedbackRecord record) {
        int x = this.listRight + 20;
        int width = this.panelRight - 14 - x;
        int y = this.recordsTop + 6;
        graphics.drawString(this.font, record.title == null || record.title.isBlank() ? "（无标题）" : record.title,
                x, y, COLOR_WHITE, false);
        y += 13;
        String meta = StrinovaFeedback.typeLabel(record.type) + " · " + this.formatRecordTime(record.time) + " · "
                + Component.translatable(record.success
                ? "config.strinova.feedback.success"
                : "config.strinova.feedback.failed").getString();
        graphics.drawString(this.font, meta, x, y, record.success ? COLOR_OK : COLOR_ERR, false);
        y += 13;
        if (record.contact != null && !record.contact.isBlank()) {
            y = this.drawSection(graphics, "config.strinova.feedback.detail.contact", record.contact, x, y, width, COLOR_TEXT);
        }
        y = this.drawSection(graphics, "config.strinova.feedback.detail.description", record.description,
                x, y, width, COLOR_TEXT);
        y = this.drawSection(graphics, "config.strinova.feedback.detail.steps", record.steps, x, y, width, COLOR_TEXT);
        y = this.drawSection(graphics, "config.strinova.feedback.detail.expected", record.expected,
                x, y, width, COLOR_TEXT);
        if (record.success) {
            this.drawSection(graphics, "config.strinova.feedback.detail.response", record.response,
                    x, y, width, COLOR_MUTED);
        } else {
            this.drawSection(graphics, "config.strinova.feedback.detail.error", record.error,
                    x, y, width, COLOR_ERR);
        }
    }

    /** 画一个小节：标题 + 自动换行正文；超出详情区时截断。返回下一个 y。 */
    private int drawSection(GuiGraphics graphics, String labelKey, String text, int x, int y, int width, int color) {
        if (text == null || text.isBlank()) {
            return y;
        }
        graphics.drawString(this.font, Component.translatable(labelKey).getString(), x, y, COLOR_MUTED, false);
        y += 11;
        List<FormattedCharSequence> lines = this.font.split(Component.literal(text), width);
        for (FormattedCharSequence line : lines) {
            if (y > this.recordsBottom - 10) {
                graphics.drawString(this.font, "…", x, y, COLOR_MUTED, false);
                return y;
            }
            graphics.drawString(this.font, line, x, y, color, false);
            y += 10;
        }
        return y + 5;
    }

    private void drawSettings(GuiGraphics graphics) {
        int x = this.panelLeft + 24;
        int width = this.panelRight - 48;
        graphics.drawString(this.font, Component.translatable("config.strinova.feedback.endpoint_field").getString(),
                x, this.contentTop + 2, COLOR_WHITE, false);
        graphics.drawString(this.font, Component.translatable("config.strinova.feedback.endpoint_example").getString(),
                x, this.contentTop + 42, COLOR_MUTED, false);
        graphics.drawString(this.font, Component.translatable("config.strinova.feedback.endpoint_default_hint").getString(),
                x, this.contentTop + 54, 0x8A8A8A, false);

        // 说明
        int y = this.contentTop + 100;
        String[] hintKeys = {
                "config.strinova.feedback.settings_hint.1",
                "config.strinova.feedback.settings_hint.2",
                "config.strinova.feedback.settings_hint.3",
                "config.strinova.feedback.settings_hint.4"
        };
        for (String key : hintKeys) {
            for (FormattedCharSequence line : this.font.split(
                    Component.translatable(key), width)) {
                graphics.drawString(this.font, line, x, y, COLOR_TEXT, false);
                y += 10;
            }
        }

        // 自动附带信息预览
        int envY = this.contentTop + 190;
        graphics.drawString(this.font, Component.translatable("config.strinova.feedback.env_preview").getString(),
                x, envY, COLOR_WHITE, false);
        envY += 12;
        boolean include = StrinovaHudConfig.get().feedbackIncludeSystemInfo;
        if (include) {
            for (java.util.Map.Entry<String, String> entry : StrinovaFeedback.environmentFields().entrySet()) {
                if (envY > this.contentBottom - 20) {
                    break;
                }
                String line = "  " + entry.getKey() + ": " + entry.getValue();
                graphics.drawString(this.font, line, x, envY, COLOR_MUTED, false);
                envY += 10;
            }
        } else {
            graphics.drawString(this.font,
                    Component.translatable("config.strinova.feedback.auto_info.off").getString(),
                    x, envY, COLOR_MUTED, false);
        }

        if (!this.settingsStatus.isEmpty()) {
            graphics.drawString(this.font, this.settingsStatus, x, this.contentBottom - 4,
                    this.settingsStatusColor, false);
        }
    }

    // ==================== 提交页交互 ====================

    private Component typeButtonLabel() {
        return Component.translatable("config.strinova.feedback.type_field")
                .append(Component.translatable(TYPE_KEYS[this.selectedType]));
    }

    private void cycleType() {
        this.selectedType = (this.selectedType + 1) % TYPES.length;
        if (this.typeButton != null) {
            this.typeButton.setMessage(this.typeButtonLabel());
        }
    }

    private void onSubmit() {
        if (this.submitting) {
            return;
        }
        StrinovaHudConfig config = StrinovaHudConfig.get();
        String endpoint = StrinovaFeedback.effectiveEndpoint();
        if (!StrinovaFeedback.isValidEndpoint(endpoint)) {
            this.switchTab(2);
            this.settingsStatus = Component.translatable("config.strinova.feedback.need_endpoint").getString();
            this.settingsStatusColor = COLOR_ERR;
            return;
        }
        String title = this.titleBox.getValue().trim();
        String description = this.descBox.getValue().trim();
        if (title.length() < 2) {
            this.submitStatus = Component.translatable("config.strinova.feedback.need_title").getString();
            this.submitStatusColor = COLOR_ERR;
            return;
        }
        if (description.length() < 10) {
            this.submitStatus = Component.translatable("config.strinova.feedback.need_description").getString();
            this.submitStatusColor = COLOR_ERR;
            return;
        }
        StrinovaHudConfig.FeedbackRecord record = new StrinovaHudConfig.FeedbackRecord();
        record.time = LocalDateTime.now().format(NEW_TIME);
        record.type = TYPES[this.selectedType];
        record.title = title;
        record.description = description;
        record.steps = this.stepsBox.getValue().trim();
        record.expected = this.expectedBox.getValue().trim();
        record.contact = this.contactBox.getValue().trim();
        record.buildTag = StrinovaFeedback.buildTag();

        this.submitting = true;
        if (this.submitButton != null) {
            this.submitButton.active = false;
        }
        this.submitStatus = Component.translatable("config.strinova.feedback.submitting").getString();
        this.submitStatusColor = COLOR_WARN;
        StrinovaFeedback.submitAsync(record, endpoint, config.feedbackIncludeSystemInfo,
                (success, detail) -> {
                    this.submitting = false;
                    if (this.submitButton != null) {
                        this.submitButton.active = this.tab == 0;
                    }
                    record.success = success;
                    if (success) {
                        record.response = detail;
                        record.error = "";
                    } else {
                        record.error = detail;
                        record.response = "";
                    }
                    StrinovaHudConfig.get().addFeedbackRecord(record);
                    if (Minecraft.getInstance().screen == this) {
                        if (success) {
                            this.submitStatus = Component.translatable("config.strinova.feedback.submit_ok").getString();
                            this.submitStatusColor = COLOR_OK;
                            this.clearForm();
                        } else {
                            this.submitStatus = Component.translatable("config.strinova.feedback.submit_fail").getString()
                                    + detail;
                            this.submitStatusColor = COLOR_ERR;
                        }
                        this.refreshRecords();
                    }
                });
    }

    private void clearForm() {
        this.titleBox.setValue("");
        this.descBox.setValue("");
        this.stepsBox.setValue("");
        this.expectedBox.setValue("");
        this.contactBox.setValue("");
    }

    // ==================== 提交记录页交互 ====================

    private List<StrinovaHudConfig.FeedbackRecord> records() {
        return StrinovaHudConfig.get().feedbackRecords();
    }

    private int pageCount(int size) {
        return Math.max(1, (size + this.rowsPerPage() - 1) / this.rowsPerPage());
    }

    private String formatRecordTime(String time) {
        if (time == null || time.isBlank()) {
            return "";
        }
        try {
            return LocalDateTime.parse(time, NEW_TIME).format(OLD_TIME);
        } catch (Exception exception) {
            return time.length() > 16 ? time.substring(5, 16) : time;
        }
    }

    private int rowIndexAt(int x, int y) {
        if (x < this.listLeft || x > this.listRight || y < this.recordsTop || y > this.recordsBottom) {
            return -1;
        }
        int row = (y - this.recordsTop) / LIST_ROW_HEIGHT;
        int index = this.page * this.rowsPerPage() + row;
        return index < this.records().size() ? index : -1;
    }

    private void refreshRecords() {
        List<StrinovaHudConfig.FeedbackRecord> records = this.records();
        int size = records.size();
        int pages = this.pageCount(size);
        this.page = Math.max(0, Math.min(pages - 1, this.page));
        if (size == 0) {
            this.selectedRecord = -1;
        } else if (this.selectedRecord < 0) {
            this.selectedRecord = 0;
        } else if (this.selectedRecord >= size) {
            this.selectedRecord = size - 1;
        }
        if (this.prevButton != null) {
            this.prevButton.active = this.tab == 1 && this.page > 0;
        }
        if (this.nextButton != null) {
            this.nextButton.active = this.tab == 1 && this.page < pages - 1;
        }
        if (this.deleteButton != null) {
            this.deleteButton.active = this.tab == 1 && this.selectedRecord >= 0 && size > 0;
        }
        if (this.clearButton != null) {
            this.clearButton.active = this.tab == 1 && size > 0;
        }
        if (this.resubmitButton != null) {
            this.resubmitButton.active = this.tab == 1 && this.selectedRecord >= 0 && size > 0 && !this.submitting;
        }
    }

    private void pagePrevious() {
        if (this.page > 0) {
            this.page--;
            this.refreshRecords();
        }
    }

    private void pageNext() {
        if (this.page < this.pageCount(this.records().size()) - 1) {
            this.page++;
            this.refreshRecords();
        }
    }

    private void deleteSelected() {
        int index = this.selectedRecord;
        if (index < 0) {
            return;
        }
        StrinovaHudConfig.get().removeFeedbackRecord(index);
        this.refreshRecords();
        this.recordStatus = Component.translatable("config.strinova.feedback.deleted").getString();
        this.recordStatusColor = COLOR_MUTED;
    }

    private void clearAll() {
        StrinovaHudConfig.get().clearFeedbackRecords();
        this.page = 0;
        this.selectedRecord = -1;
        this.refreshRecords();
        this.recordStatus = Component.translatable("config.strinova.feedback.cleared").getString();
        this.recordStatusColor = COLOR_MUTED;
    }

    private void resubmitSelected() {
        if (this.submitting) {
            return;
        }
        int index = this.selectedRecord;
        List<StrinovaHudConfig.FeedbackRecord> records = this.records();
        if (index < 0 || index >= records.size()) {
            return;
        }
        StrinovaHudConfig config = StrinovaHudConfig.get();
        String endpoint = StrinovaFeedback.effectiveEndpoint();
        if (!StrinovaFeedback.isValidEndpoint(endpoint)) {
            this.switchTab(2);
            this.settingsStatus = Component.translatable("config.strinova.feedback.need_endpoint").getString();
            this.settingsStatusColor = COLOR_ERR;
            return;
        }
        StrinovaHudConfig.FeedbackRecord record = records.get(index);
        this.submitting = true;
        this.recordStatus = Component.translatable("config.strinova.feedback.resubmitting").getString();
        this.recordStatusColor = COLOR_WARN;
        this.refreshRecords();
        StrinovaFeedback.submitAsync(record, endpoint, config.feedbackIncludeSystemInfo,
                (success, detail) -> {
                    this.submitting = false;
                    record.success = success;
                    record.time = LocalDateTime.now().format(NEW_TIME);
                    record.buildTag = StrinovaFeedback.buildTag();
                    if (success) {
                        record.response = detail;
                        record.error = "";
                    } else {
                        record.error = detail;
                        record.response = "";
                    }
                    StrinovaHudConfig.get().save();
                    if (Minecraft.getInstance().screen == this) {
                        this.recordStatus = (success
                                ? Component.translatable("config.strinova.feedback.resubmit_ok")
                                : Component.translatable("config.strinova.feedback.resubmit_fail")).getString()
                                + (success ? "" : detail);
                        this.recordStatusColor = success ? COLOR_OK : COLOR_ERR;
                        this.refreshRecords();
                    }
                });
    }

    // ==================== 设置页交互 ====================

    private Component infoToggleLabel() {
        return Component.translatable("config.strinova.feedback.include_info")
                .append(": ")
                .append(Component.translatable(StrinovaHudConfig.get().feedbackIncludeSystemInfo
                        ? "options.on" : "options.off"));
    }

    private void toggleIncludeInfo() {
        StrinovaHudConfig config = StrinovaHudConfig.get();
        config.feedbackIncludeSystemInfo = !config.feedbackIncludeSystemInfo;
        config.save();
        if (this.toggleInfoButton != null) {
            this.toggleInfoButton.setMessage(this.infoToggleLabel());
        }
        this.settingsStatus = Component.translatable(config.feedbackIncludeSystemInfo
                ? "config.strinova.feedback.info_on"
                : "config.strinova.feedback.info_off").getString();
        this.settingsStatusColor = COLOR_MUTED;
    }

    private void saveEndpoint() {
        StrinovaHudConfig config = StrinovaHudConfig.get();
        String value = this.endpointBox.getValue().trim();
        config.feedbackFormspreeUrl = value;
        config.save();
        if (value.isBlank()) {
            this.settingsStatus = Component.translatable("config.strinova.feedback.default_used").getString();
            this.settingsStatusColor = COLOR_OK;
            this.endpointBox.setValue(StrinovaFeedback.DEFAULT_ENDPOINT);
        } else if (StrinovaFeedback.isValidEndpoint(value)) {
            this.settingsStatus = Component.translatable("config.strinova.feedback.saved").getString();
            this.settingsStatusColor = COLOR_OK;
        } else {
            this.settingsStatus = Component.translatable("config.strinova.feedback.saved_invalid").getString();
            this.settingsStatusColor = COLOR_ERR;
        }
    }

    private void openFormspreeSite() {
        try {
            Util.getPlatform().openUri("https://formspree.io/");
        } catch (Throwable ignored) {
            // 打不开浏览器时忽略
        }
    }

    // ==================== 事件 ====================

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && this.tab == 1) {
            int index = this.rowIndexAt((int) Math.round(this.uiMouseX(mouseX)),
                    (int) Math.round(this.uiMouseY(mouseY)));
            if (index >= 0) {
                this.selectedRecord = index;
                this.refreshRecords();
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (this.tab == 1) {
            int x = (int) Math.round(this.uiMouseX(mouseX));
            int y = (int) Math.round(this.uiMouseY(mouseY));
            if (x >= this.listLeft && x <= this.listRight && y >= this.recordsTop && y <= this.recordsBottom) {
                if (delta > 0) {
                    this.pagePrevious();
                } else if (delta < 0) {
                    this.pageNext();
                }
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, delta);
    }

    @Override
    public void onClose() {
        StrinovaHudConfig.get().save();
        Minecraft.getInstance().setScreen(this.parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
