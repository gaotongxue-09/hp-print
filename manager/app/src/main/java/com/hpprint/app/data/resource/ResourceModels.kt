package com.hpprint.app.data.resource

/** 打印资源分组：字帖 / 口算 / 涂色与学习。 */
enum class ResourceGroup(val label: String) {
    ZITIE("字帖"),
    KOUSUAN("口算"),
    TUSE("涂色与学习"),
}

enum class ResourceIcon {
    HANZI, BIHUA, CIZU, DUANLUO, PINYIN, ALPHABET, WORD, PAREN, NUMBER, PEN,
    KOUSUAN,
    COLOR, MANDALA, TRACE, WORDSEARCH, SUDOKU, MAZE, GRID, CALENDAR, TEXT, PHOTO,
}

data class ResourceTool(
    val id: String,
    val group: ResourceGroup,
    val name: String,
    val summary: String,
    val icon: ResourceIcon,
)

/** 参数控件描述：21 个工具共用同一套声明式控件与渲染逻辑。 */
sealed class ResourceControl {
    abstract val key: String
    abstract val label: String
    abstract val defaultValue: String

    data class Segment(
        override val key: String,
        override val label: String,
        val options: List<String>,
        override val defaultValue: String,
    ) : ResourceControl()

    data class Number(
        override val key: String,
        override val label: String,
        val min: Int,
        val max: Int,
        override val defaultValue: String,
    ) : ResourceControl()

    data class Toggle(
        override val key: String,
        override val label: String,
        override val defaultValue: String,
    ) : ResourceControl()

    data class Text(
        override val key: String,
        override val label: String,
        override val defaultValue: String,
        val multiline: Boolean = false,
    ) : ResourceControl()

    data class Multi(
        override val key: String,
        override val label: String,
        val options: List<String>,
        override val defaultValue: String,
    ) : ResourceControl()

    data class Swatch(
        override val key: String,
        override val label: String,
        val options: List<Long>,
        override val defaultValue: String,
    ) : ResourceControl()
}

object ResourceCatalog {

    val tools: List<ResourceTool> = listOf(
        ResourceTool("hanzi", ResourceGroup.ZITIE, "汉字", "田字格 / 米字格 · 拼音描红", ResourceIcon.HANZI),
        ResourceTool("bihua", ResourceGroup.ZITIE, "笔画", "18 种基本笔画描红", ResourceIcon.BIHUA),
        ResourceTool("cizu", ResourceGroup.ZITIE, "词组", "词语描红与空白练习", ResourceIcon.CIZU),
        ResourceTool("duanluo", ResourceGroup.ZITIE, "段落", "作文格段落抄写", ResourceIcon.DUANLUO),
        ResourceTool("pinyin", ResourceGroup.ZITIE, "拼音", "四线格拼音描红", ResourceIcon.PINYIN),
        ResourceTool("alphabet", ResourceGroup.ZITIE, "字母", "A-Z / a-z 字母练习", ResourceIcon.ALPHABET),
        ResourceTool("word", ResourceGroup.ZITIE, "单词", "英文单词手写练习", ResourceIcon.WORD),
        ResourceTool("paren", ResourceGroup.ZITIE, "英文段落", "两线格英文段落", ResourceIcon.PAREN),
        ResourceTool("number", ResourceGroup.ZITIE, "数字", "0-9 数字描红", ResourceIcon.NUMBER),
        ResourceTool("pen", ResourceGroup.ZITIE, "控笔", "12 种控笔线条练习", ResourceIcon.PEN),

        ResourceTool("kousuan", ResourceGroup.KOUSUAN, "口算练习", "1-6 年级 · 加减乘除 · 4-40 题", ResourceIcon.KOUSUAN),

        ResourceTool("color", ResourceGroup.TUSE, "在线涂色", "6 个内置图案 · 点击填色", ResourceIcon.COLOR),
        ResourceTool("mandala", ResourceGroup.TUSE, "曼陀罗", "6-16 瓣 · 2-5 层生成器", ResourceIcon.MANDALA),
        ResourceTool("trace", ResourceGroup.TUSE, "描红", "英文 / 字母手写描红", ResourceIcon.TRACE),
        ResourceTool("wordsearch", ResourceGroup.TUSE, "单词搜索", "8-15 格 · 八方向布局", ResourceIcon.WORDSEARCH),
        ResourceTool("sudoku", ResourceGroup.TUSE, "数独", "三档难度 · 可打印答案", ResourceIcon.SUDOKU),
        ResourceTool("maze", ResourceGroup.TUSE, "迷宫", "5-30 行列 · 唯一通路", ResourceIcon.MAZE),
        ResourceTool("grid", ResourceGroup.TUSE, "方格纸", "15 种纸型 · 间距可调", ResourceIcon.GRID),
        ResourceTool("calendar", ResourceGroup.TUSE, "日历", "1900-2100 年月历", ResourceIcon.CALENDAR),
        ResourceTool("text", ResourceGroup.TUSE, "文字效果", "6 种效果 · 字号可调", ResourceIcon.TEXT),
        ResourceTool("photo", ResourceGroup.TUSE, "照片转线稿", "本地边缘检测生成线稿", ResourceIcon.PHOTO),
    )

    val byId: Map<String, ResourceTool> = tools.associateBy { it.id }

    fun tool(id: String): ResourceTool = byId[id] ?: tools.first()

    fun group(group: ResourceGroup): List<ResourceTool> = tools.filter { it.group == group }

    /** 同族工具：三级页顶部 chips 使用。 */
    fun family(tool: ResourceTool): List<ResourceTool> = group(tool.group)
}

object ResourceDefaults {

    val CN_GRIDS = listOf("田字格", "米字格", "回宫格", "九宫格", "回田格", "回米格", "作文格", "空白")
    val EN_GRIDS = listOf("四线格", "两线格", "单线格", "横线格")
    val CN_FONTS = listOf("楷体", "楷体粗", "毛笔楷书", "行书", "龙藏体", "小薇体", "快乐体", "宋体", "黑体")
    val EN_FONTS = listOf("Caveat", "Dancing", "Shadows", "标准体")
    val STROKES = listOf(
        "横", "竖", "撇", "捺", "点", "提", "横折", "横钩", "竖钩", "竖提",
        "斜钩", "卧钩", "弯钩", "竖弯", "竖弯钩", "横折钩", "撇折", "撇点",
    )
    val PEN_PATTERNS = listOf(
        "横线", "竖线", "斜线", "折线", "波浪线", "弧线",
        "圆圈", "螺旋", "8字", "方框", "三角形", "十字",
    )
    val GRID_PAPERS = listOf(
        "方格", "小方格", "横线", "竖线", "点阵", "田字格", "米字格", "四线格",
        "五线谱", "坐标纸", "三角", "菱形", "砖纹", "波浪", "十字",
    )
    val TEXT_FX = listOf("气泡字", "3D立体", "霓虹光", "空心字", "渐变字", "阴影字")
    val PAGES = listOf("蝴蝶", "小鱼", "花朵", "房子", "汽车", "火箭")
    val TRACE_FONTS = listOf("Shadows", "Caveat", "Dancing", "标准体")
    val COLOR_PALETTE = listOf(
        0xFFE24E4EL, 0xFFF5A623L, 0xFFF7E04BL, 0xFF7ED321L, 0xFF4A90E2L, 0xFF8E5BD9L,
        0xFFE882C1L, 0xFF8D6E63L, 0xFF5D4037L, 0xFF37474FL, 0xFFFFFFFFL, 0xFF000000L,
    )
    val SWATCHES = listOf(0xFFE78A8AL, 0xFF444444L, 0xFF9FB2C8L, 0xFFD0342CL, 0xFF4A90E2L, 0xFF2E7D32L)

    /** 页面版式：竖版 A4 / 横版 A4，所有资源工具共用。 */
    val ORIENTATIONS = listOf("竖版", "横版")

    fun controls(toolId: String): List<ResourceControl> =
        listOf(ResourceControl.Segment("orientation", "版式", ORIENTATIONS, "竖版")) + toolControls(toolId)

    private fun toolControls(toolId: String): List<ResourceControl> = when (toolId) {
        "hanzi" -> zitie(
            content = "天地人你 口手足耳 一二三 上中下",
            defaultFont = "楷体", defaultGrid = "田字格", cols = 10, rows = 8,
            showPinyin = true,
        )
        "bihua" -> listOf(
            ResourceControl.Multi("strokes", "选择笔画", STROKES, STROKES.take(8).joinToString(",")),
            ResourceControl.Number("cols", "每行字数", 2, 12, "6"),
            ResourceControl.Number("rows", "行数", 2, 20, "8"),
            ResourceControl.Number("trace", "描红次数", 0, 8, "1"),
            ResourceControl.Number("blankRows", "空白行数", 0, 10, "1"),
            ResourceControl.Text("title", "标题", ""),
            ResourceControl.Toggle("showTitle", "显示标题", "false"),
            ResourceControl.Swatch("traceColor", "描红颜色", SWATCHES, "E78A8A"),
            ResourceControl.Swatch("inkColor", "文字颜色", SWATCHES, "444444"),
            ResourceControl.Swatch("lineColor", "线条颜色", SWATCHES, "9FB2C8"),
        )
        "cizu" -> zitie(
            content = "春天 花朵 学校 太阳 妈妈",
            defaultFont = "楷体", defaultGrid = "田字格", cols = 6, rows = 8,
        )
        "duanluo" -> zitie(
            content = "我爱我的祖国。我们好好学习，天天向上。",
            defaultFont = "楷体", defaultGrid = "作文格", cols = 8, rows = 10,
        )
        "pinyin" -> zitie(
            content = "b p m f d t n l g k h",
            defaultFont = "楷体", defaultGrid = "四线格", cols = 8, rows = 6, lineMode = true,
        )
        "alphabet" -> listOf(
            ResourceControl.Toggle("upper", "字母形式（开=大写）", "true"),
            ResourceControl.Segment("font", "字体", EN_FONTS, "Shadows"),
            ResourceControl.Segment("grid", "格子类型", EN_GRIDS, "四线格"),
            ResourceControl.Number("cols", "每行字数", 2, 24, "8"),
            ResourceControl.Number("rows", "行数", 2, 30, "6"),
            ResourceControl.Number("trace", "描红次数", 0, 8, "1"),
            ResourceControl.Number("blankRows", "空白行数", 0, 10, "1"),
            ResourceControl.Text("title", "标题", ""),
            ResourceControl.Toggle("showTitle", "显示标题", "false"),
            ResourceControl.Swatch("traceColor", "描红颜色", SWATCHES, "E78A8A"),
            ResourceControl.Swatch("inkColor", "文字颜色", SWATCHES, "444444"),
            ResourceControl.Swatch("lineColor", "线条颜色", SWATCHES, "9FB2C8"),
        )
        "word" -> zitie(
            content = "cat dog bird fish book",
            defaultFont = "Caveat", defaultGrid = "四线格", cols = 8, rows = 6,
            lineMode = true, enFonts = true,
        )
        "paren" -> zitie(
            content = "The quick brown fox jumps over the lazy dog.",
            defaultFont = "Caveat", defaultGrid = "两线格", cols = 8, rows = 6,
            lineMode = true, enFonts = true,
        )
        "number" -> zitie(
            content = "0 1 2 3 4 5 6 7 8 9",
            defaultFont = "楷体", defaultGrid = "田字格", cols = 10, rows = 6,
        )
        "pen" -> listOf(
            ResourceControl.Multi("penPatterns", "控笔图案", PEN_PATTERNS, PEN_PATTERNS.take(8).joinToString(",")),
            ResourceControl.Number("cols", "每行个数", 2, 20, "8"),
            ResourceControl.Number("rows", "行数", 2, 20, "8"),
            ResourceControl.Text("title", "标题", ""),
            ResourceControl.Toggle("showTitle", "显示标题", "false"),
            ResourceControl.Swatch("traceColor", "线条颜色", SWATCHES, "E78A8A"),
        )
        "kousuan" -> listOf(
            ResourceControl.Segment("grade", "年级", listOf("1", "2", "3", "4", "5", "6"), "2"),
            ResourceControl.Multi("ops", "运算类型", listOf("加法", "减法", "乘法", "除法"), "加法,减法"),
            ResourceControl.Number("count", "题目数量", 4, 40, "20"),
            ResourceControl.Text("title", "试卷标题", ""),
            ResourceControl.Toggle("showAnswer", "题中显示答案", "false"),
            ResourceControl.Toggle("answerZone", "参考答案区", "true"),
            ResourceControl.Toggle("meta", "姓名/日期/得分行", "true"),
            ResourceControl.Toggle("negative", "允许负数（5-6 年级）", "false"),
            ResourceControl.Segment("dpi", "导出清晰度", listOf("72", "150", "200", "300"), "300"),
            ResourceControl.Segment("format", "图片格式", listOf("PNG", "JPEG"), "PNG"),
        )
        "color" -> listOf(
            ResourceControl.Segment("page", "选择图案", PAGES, PAGES.first()),
        )
        "mandala" -> listOf(
            ResourceControl.Segment("fold", "花瓣数", listOf("6", "8", "10", "12", "16"), "8"),
            ResourceControl.Segment("rings", "层数", listOf("2", "3", "4", "5"), "3"),
        )
        "trace" -> listOf(
            ResourceControl.Text("content", "要描红的文字/字母", "ABC abc 123", multiline = true),
            ResourceControl.Segment("font", "字体", TRACE_FONTS, "Shadows"),
        )
        "wordsearch" -> listOf(
            ResourceControl.Text("words", "单词（空格分隔）", "apple banana orange grape mango", multiline = true),
            ResourceControl.Segment("size", "网格大小", listOf("8", "10", "12", "15"), "10"),
        )
        "sudoku" -> listOf(
            ResourceControl.Segment("difficulty", "难度", listOf("简单", "中等", "困难"), "简单"),
            ResourceControl.Toggle("solution", "显示答案", "false"),
        )
        "maze" -> listOf(
            ResourceControl.Number("cols", "列数", 5, 30, "15"),
            ResourceControl.Number("rows", "行数", 5, 30, "12"),
        )
        "grid" -> listOf(
            ResourceControl.Segment("type", "纸型", GRID_PAPERS, "方格"),
            ResourceControl.Number("spacing", "间距", 10, 60, "24"),
        )
        "calendar" -> listOf(
            ResourceControl.Number("year", "年份", 1900, 2100, java.util.Calendar.getInstance().get(java.util.Calendar.YEAR).toString()),
            ResourceControl.Segment("month", "月份", (1..12).map { "${it}月" }, "${java.util.Calendar.getInstance().get(java.util.Calendar.MONTH) + 1}月"),
        )
        "text" -> listOf(
            ResourceControl.Text("content", "文字", "你好"),
            ResourceControl.Segment("fx", "效果", TEXT_FX, "气泡字"),
            ResourceControl.Number("size", "字号", 30, 200, "90"),
        )
        "photo" -> listOf(
            ResourceControl.Number("threshold", "线稿阈值", 5, 50, "18"),
        )
        else -> emptyList()
    }

    private fun zitie(
        content: String,
        defaultFont: String,
        defaultGrid: String,
        cols: Int,
        rows: Int,
        showPinyin: Boolean = false,
        lineMode: Boolean = false,
        enFonts: Boolean = false,
    ): List<ResourceControl> {
        val list = mutableListOf<ResourceControl>()
        list += ResourceControl.Text("content", if (lineMode) "内容（空格分隔）" else "内容", content, multiline = true)
        list += ResourceControl.Segment("font", "字体", if (enFonts) EN_FONTS else CN_FONTS, defaultFont)
        list += ResourceControl.Segment("grid", "格子类型", if (lineMode) EN_GRIDS else CN_GRIDS, defaultGrid)
        list += ResourceControl.Number("cols", "每行字数", 2, 24, cols.toString())
        list += ResourceControl.Number("rows", "行数", 2, 30, rows.toString())
        list += ResourceControl.Number("trace", "描红次数", 0, 8, "1")
        if (showPinyin) list += ResourceControl.Toggle("showPinyin", "显示拼音", "false")
        list += ResourceControl.Text("title", "标题", "")
        list += ResourceControl.Toggle("showTitle", "显示标题", "false")
        list += ResourceControl.Swatch("traceColor", "描红颜色", SWATCHES, "E78A8A")
        list += ResourceControl.Swatch("inkColor", "文字颜色", SWATCHES, "444444")
        list += ResourceControl.Swatch("lineColor", "线条颜色", SWATCHES, "9FB2C8")
        list += ResourceControl.Number("blankRows", "空白行数", 0, 10, "1")
        return list
    }

    fun defaults(toolId: String): Map<String, String> =
        controls(toolId).associate { it.key to it.defaultValue } +
            mapOf("seed" to "1")
}

/** 渲染参数读取器：所有工具共用，避免 21 套配置类。 */
class ResourceParams(private val map: Map<String, String>) {
    fun str(key: String, def: String = ""): String = map[key]?.takeIf { it.isNotEmpty() } ?: def
    fun int(key: String, def: Int): Int = map[key]?.toIntOrNull() ?: def
    fun bool(key: String, def: Boolean = false): Boolean =
        when (map[key]) {
            "true" -> true
            "false" -> false
            else -> def
        }
    fun list(key: String): List<String> =
        map[key].orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }
    fun color(key: String, def: Long): Int {
        val v = map[key]?.toLongOrNull(16) ?: def
        return (v or 0xFF000000L).toInt()
    }
}
