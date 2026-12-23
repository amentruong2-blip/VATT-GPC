package com.vatt.gpc.ui.autoedit;import java.util.Locale

enum class AutoEditTextKey {
    BACK, TITLE, DESCRIPTION, PROJECT_TITLE, TITLE_DURATION, CHOOSE_VIDEO,
    CHOOSE_OTHER_VIDEO, CHOOSE_MUSIC, CHOOSE_OTHER_MUSIC, BACKGROUND_MUSIC,
    MUSIC_VOLUME, REMOVE_MUSIC, VIDEO, ATTACHED_SUBTITLES, EXPORT_FILE,
    OPEN_VIDEO, CANCEL, MODEL_INSTALLED, MODEL_NOT_INSTALLED, DOWNLOAD_MODEL,
    RELOAD_MODEL, DOWNLOADING_MODEL, EXTRACTING_MODEL, STARTING, RUNNING,
    EXPORTING, COMPLETED, FAILED, PROJECT_SAVED, PROJECT_SAVE_FAILED, QUALITY_OK, QUALITY_CHECK, AI_TITLE, AI_SUBTITLE_CORRECTIONS, AI_CUT_POINTS, GALLERY, OPEN_VIDEO_FAILED, EXPORT_FILE_MISSING, GALLERY_CREATE_FAILED, GALLERY_WRITE_FAILED, NO_SPEECH
}

object AutoEditStrings {
    private fun values(vararg texts: String): Map<AutoEditTextKey, String> {
        require(texts.size == AutoEditTextKey.entries.size)
        return AutoEditTextKey.entries.zip(texts).toMap()
    }

    private val translations = mapOf(
        "vi" to values("Quay lại", "AI Auto Edit", "AI phân tích âm thanh, loại bỏ khoảng lặng dài, lập kế hoạch dựng, kiểm tra chất lượng và xuất video 1080p.", "Tiêu đề dự án", "Thời lượng tiêu đề", "Chọn video", "Chọn video khác", "Chọn nhạc nền", "Chọn nhạc nền khác", "Nhạc nền", "Âm lượng nhạc nền", "Xóa nhạc nền", "Video", "Phụ đề kèm theo", "File xuất", "Mở video", "Hủy", "Model ASR đã cài", "Model ASR chưa cài", "Tải model ASR", "Tải lại model ASR", "Đang tải model ASR", "Đang giải nén model ASR", "Đang bắt đầu Auto Edit", "ĐANG AUTO EDIT", "Đang xuất video", "Auto Edit hoàn tất", "Auto Edit thất bại", "Đã lưu dự án.", "Không lưu được dự án; file xuất vẫn được giữ.", "Chất lượng: ĐẠT", "Chất lượng: CẦN KIỂM TRA", "Tiêu đề AI", "Điều chỉnh phụ đề AI", "Điểm cắt AI (ms)", "Thư viện", "Không mở được video.", "Không tìm thấy file xuất.", "Không tạo được mục Thư viện.", "Không ghi được vào Thư viện.", "Không nhận dạng được giọng nói."),
        "en" to values("Back", "AI Auto Edit", "AI analyzes audio, removes long silences, builds an edit plan, checks quality, and exports in 1080p.", "Project title", "Title duration", "Choose video", "Choose another video", "Choose background music", "Choose different background music", "Background music", "Background music volume", "Remove background music", "Video", "Attached subtitles", "Exported file", "Open video", "Cancel", "ASR model installed", "ASR model not installed", "Download ASR model", "Download ASR model again", "Downloading ASR model", "Extracting ASR model", "Starting Auto Edit", "AUTO EDIT RUNNING", "Exporting video", "Auto Edit completed", "Auto Edit failed", "Project saved.", "Project save failed; exported file retained.", "Quality: PASS", "Quality: CHECK", "AI title", "AI subtitle corrections", "AI cut points (ms)", "Gallery", "Could not open video.", "Export file not found.", "Could not create Gallery item.", "Could not write to Gallery.", "No speech recognized."),
        "hi" to values("वापस", "AI ऑटो एडिट", "AI ऑडियो का विश्लेषण करता है, लंबे मौन हटाता है, संपादन योजना बनाता है और 1080p में निर्यात करता है।", "प्रोजेक्ट शीर्षक", "शीर्षक अवधि", "वीडियो चुनें", "दूसरा वीडियो चुनें", "बैकग्राउंड संगीत चुनें", "दूसरा संगीत चुनें", "बैकग्राउंड संगीत", "संगीत की आवाज़", "संगीत हटाएँ", "वीडियो", "संलग्न उपशीर्षक", "निर्यात फ़ाइल", "वीडियो खोलें", "रद्द करें", "ASR मॉडल इंस्टॉल है", "ASR मॉडल इंस्टॉल नहीं है", "ASR मॉडल डाउनलोड करें", "ASR मॉडल फिर डाउनलोड करें", "ASR मॉडल डाउनलोड हो रहा है", "ASR मॉडल निकाला जा रहा है", "ऑटो एडिट शुरू हो रहा है", "ऑटो एडिट चल रहा है", "वीडियो निर्यात हो रहा है", "ऑटो एडिट पूरा हुआ", "ऑटो एडिट विफल हुआ", "प्रोजेक्ट सहेजा गया।", "प्रोजेक्ट सहेजा नहीं जा सका; निर्यात फ़ाइल रखी गई।", "गुणवत्ता: उत्तीर्ण", "गुणवत्ता: जांचें", "AI शीर्षक", "AI उपशीर्षक सुधार", "AI कट बिंदु (ms)", "गैलरी", "वीडियो नहीं खुल सका।", "निर्यात फ़ाइल नहीं मिली।", "गैलरी आइटम नहीं बन सका।", "गैलरी में नहीं लिखा जा सका।", "कोई वाणी पहचानी नहीं गई।"),
        "zh-rCN" to values("返回", "AI 自动剪辑", "AI 分析音频、删除长时间静音、制定剪辑计划并导出 1080p 视频。", "项目标题", "标题时长", "选择视频", "选择其他视频", "选择背景音乐", "选择其他背景音乐", "背景音乐", "背景音乐音量", "移除背景音乐", "视频", "附带字幕", "导出文件", "打开视频", "取消", "ASR 模型已安装", "ASR 模型未安装", "下载 ASR 模型", "重新下载 ASR 模型", "正在下载 ASR 模型", "正在解压 ASR 模型", "正在启动自动剪辑", "正在自动剪辑", "正在导出视频", "自动剪辑完成", "自动剪辑失败", "项目已保存。", "项目保存失败；已保留导出文件。", "质量：通过", "质量：需检查", "AI 标题", "AI 字幕修正", "AI 剪切点 (ms)", "相册", "无法打开视频。", "未找到导出文件。", "无法创建相册项目。", "无法写入相册。", "未识别到语音。"),
        "es" to values("Volver", "Edición automática con IA", "La IA analiza el audio, elimina silencios largos, crea un plan de edición y exporta en 1080p.", "Título del proyecto", "Duración del título", "Elegir vídeo", "Elegir otro vídeo", "Elegir música de fondo", "Elegir otra música", "Música de fondo", "Volumen de la música", "Quitar música", "Vídeo", "Subtítulos adjuntos", "Archivo exportado", "Abrir vídeo", "Cancelar", "Modelo ASR instalado", "Modelo ASR no instalado", "Descargar modelo ASR", "Volver a descargar el modelo ASR", "Descargando modelo ASR", "Extrayendo modelo ASR", "Iniciando edición automática", "EDICIÓN AUTOMÁTICA EN CURSO", "Exportando vídeo", "Edición automática completada", "Error en la edición automática", "Proyecto guardado.", "No se pudo guardar el proyecto; se conservó el archivo exportado.", "Calidad: APROBADA", "Calidad: REVISAR", "Título de IA", "Correcciones de subtítulos de IA", "Puntos de corte de IA (ms)", "Galería", "No se pudo abrir el video.", "Archivo exportado no encontrado.", "No se pudo crear el elemento de Galería.", "No se pudo escribir en Galería.", "No se reconoció el habla."),
        "ja" to values("戻る", "AI 自動編集", "AI が音声を分析し、長い無音部分を削除して編集計画を作成し、1080p で書き出します。", "プロジェクト名", "タイトルの長さ", "動画を選択", "別の動画を選択", "BGM を選択", "別の BGM を選択", "BGM", "BGM 音量", "BGM を削除", "動画", "追加された字幕", "書き出しファイル", "動画を開く", "キャンセル", "ASR モデルをインストール済み", "ASR モデル未インストール", "ASR モデルをダウンロード", "ASR モデルを再ダウンロード", "ASR モデルをダウンロード中", "ASR モデルを展開中", "自動編集を開始中", "自動編集中", "動画を書き出し中", "自動編集が完了しました", "自動編集に失敗しました", "プロジェクトを保存しました。", "プロジェクトを保存できませんでした。書き出しファイルは保持されています。", "品質: 合格", "品質: 要確認", "AIタイトル", "AI字幕修正", "AIカットポイント (ms)", "ギャラリー", "動画を開けませんでした。", "書き出しファイルが見つかりません。", "ギャラリー項目を作成できませんでした。", "ギャラリーに書き込めませんでした。", "音声を認識できませんでした。"),
        "ko" to values("뒤로", "AI 자동 편집", "AI가 오디오를 분석하고 긴 무음 구간을 제거하며 편집 계획을 만들고 1080p로 내보냅니다.", "프로젝트 제목", "제목 표시 시간", "동영상 선택", "다른 동영상 선택", "배경 음악 선택", "다른 배경 음악 선택", "배경 음악", "배경 음악 음량", "배경 음악 제거", "동영상", "첨부된 자막", "내보낸 파일", "동영상 열기", "취소", "ASR 모델 설치됨", "ASR 모델 미설치", "ASR 모델 다운로드", "ASR 모델 다시 다운로드", "ASR 모델 다운로드 중", "ASR 모델 압축 해제 중", "자동 편집 시작 중", "자동 편집 실행 중", "동영상 내보내는 중", "자동 편집 완료", "자동 편집 실패", "프로젝트가 저장되었습니다.", "프로젝트를 저장하지 못했습니다. 내보낸 파일은 유지됩니다.", "품질: 통과", "품질: 확인 필요", "AI 제목", "AI 자막 수정", "AI 컷 지점 (ms)", "갤러리", "동영상을 열 수 없습니다.", "내보낸 파일을 찾을 수 없습니다.", "갤러리 항목을 만들 수 없습니다.", "갤러리에 쓸 수 없습니다.", "음성을 인식하지 못했습니다."),
        "ar" to values("رجوع", "التحرير التلقائي بالذكاء الاصطناعي", "يحلل الذكاء الاصطناعي الصوت ويحذف فترات الصمت الطويلة وينشئ خطة تحرير ويصدر الفيديو بدقة 1080p.", "عنوان المشروع", "مدة العنوان", "اختيار فيديو", "اختيار فيديو آخر", "اختيار موسيقى الخلفية", "اختيار موسيقى أخرى", "موسيقى الخلفية", "مستوى صوت الموسيقى", "إزالة الموسيقى", "الفيديو", "الترجمات المرفقة", "الملف المُصدَّر", "فتح الفيديو", "إلغاء", "تم تثبيت نموذج ASR", "نموذج ASR غير مثبت", "تنزيل نموذج ASR", "إعادة تنزيل نموذج ASR", "جارٍ تنزيل نموذج ASR", "جارٍ فك ضغط نموذج ASR", "جارٍ بدء التحرير التلقائي", "التحرير التلقائي قيد التشغيل", "جارٍ تصدير الفيديو", "اكتمل التحرير التلقائي", "فشل التحرير التلقائي", "تم حفظ المشروع.", "تعذر حفظ المشروع؛ تم الاحتفاظ بالملف المصدر.", "الجودة: ناجحة", "الجودة: تحتاج إلى مراجعة", "عنوان الذكاء الاصطناعي", "تصحيحات ترجمة الذكاء الاصطناعي", "نقاط قص الذكاء الاصطناعي (ms)", "المعرض", "تعذر فتح الفيديو.", "لم يتم العثور على ملف التصدير.", "تعذر إنشاء عنصر في المعرض.", "تعذرت الكتابة في المعرض.", "لم يتم التعرف على الكلام.")
    )

    fun text(languageTag: String?, key: AutoEditTextKey): String {
        val normalized = normalizeLanguageTag(languageTag)
        return translations[normalized]?.get(key)
            ?: translations["en"]?.get(key)
            ?: key.name
    }

    private fun normalizeLanguageTag(languageTag: String?): String {
        val raw = languageTag?.trim()?.replace('_', '-')?.lowercase(Locale.ROOT).orEmpty()
        return when {
            raw == "zh-rcn" || raw == "zh-r-cn" || raw == "zh-cn" || raw.startsWith("zh-hans") -> "zh-rCN"
            raw.startsWith("vi") -> "vi"
            raw.startsWith("en") -> "en"
            raw.startsWith("hi") -> "hi"
            raw.startsWith("es") -> "es"
            raw.startsWith("ja") -> "ja"
            raw.startsWith("ko") -> "ko"
            raw.startsWith("ar") -> "ar"
            else -> "en"
        }
    }
}
