package com.example.core

import com.example.data.local.DictionaryEntity
import com.example.data.local.WritingStyleEntity

/**
 * Default seed dataset for Egyptian Language Core and the 8 generation modes.
 */
object DefaultEgyptianSeed {

    val categories = listOf(
        "vocabulary" to "مفردات عامية",
        "expression" to "تعبيرات شائعة",
        "slang" to "لغة الشباب والسلاج",
        "variation" to "تنوعات إملائية",
        "structure" to "تراكيب الجمل",
        "typing" to "أنماط الكتابة",
        "conversational" to "عبارات حوارية",
        "contextual" to "مفردات سياقية",
        "regional" to "لهجات إقليمية"
    )

    val regions = listOf("القاهرة", "الإسكندرية", "الصعيد", "الدلتا", "عام")

    fun defaultStyles(): List<WritingStyleEntity> {
        val now = System.currentTimeMillis()
        return listOf(
            WritingStyleEntity(
                id = "casual",
                name = "كتابة مصرية عامية",
                description = "أسلوب يومي طبيعي وسلس قريب من كلام الشارع المصري.",
                systemInstruction = "اكتب بالعامية المصرية الطبيعية السلسة بدون تكلف أو فصحى مصطنعة. استخدم إيقاع الكلام اليومي في القاهرة مع الحفاظ على الوضوح والتنوع في المفردات.",
                temperature = 0.85,
                isCustom = false,
                updatedAt = now
            ),
            WritingStyleEntity(
                id = "sarcastic",
                name = "حوار ساخر وكوميديا سوداء",
                description = "سخرية مصرية لاذعة، كوميديا سوداء، وقفشات ذكية من مواقف الحياة اليومية.",
                systemInstruction = "اكتب حواراً مصرياً ساخراً مليئاً بالكوميديا السوداء والإسقاطات الذكية والتهكم الجريء وخفة الدم المصرية. تجنب التكرار وابتعد عن الجمل المستهلكة.",
                temperature = 0.95,
                isCustom = false,
                updatedAt = now
            ),
            WritingStyleEntity(
                id = "conflict",
                name = "خناقات ومواجهات حادة",
                description = "جدالات ساخنة وصراعات كلامية ومشادات واقعية بين الشخصيات.",
                systemInstruction = "اكتب مشادة أو خناقة كلامية مصرية حقيقية متصاعدة التوتر بين شخصيات مختلفة، بتعابير حادة وانفعالات طبيعية من الشارع بدون تجميل أو وعظ مصطنع.",
                temperature = 0.95,
                isCustom = false,
                updatedAt = now
            ),
            WritingStyleEntity(
                id = "humorous",
                name = "محادثات كوميدية",
                description = "إفيهات ومواقف مضحكة بين أصحاب أو في الشارع والمواصلات.",
                systemInstruction = "اكتب محادثات كوميدية مصرية سريعة الإيقاع تعتمد على سوء الفهم المضحك والمفارقات والقفشات الطبيعية بين المصريين.",
                temperature = 1.0,
                isCustom = false,
                updatedAt = now
            ),
            WritingStyleEntity(
                id = "story",
                name = "قصص خيالية",
                description = "سرد قصصي مصري مشوق ببناء درامي وشخصيات حقيقية.",
                systemInstruction = "اكتب قصة خيالية مشوقة بلسان مصري معاصر، مع وصف حي للتفاصيل والشخصيات والحوارات الواقعية وبداية جاذبة ونهاية مؤثرة.",
                temperature = 0.9,
                isCustom = false,
                updatedAt = now
            ),
            WritingStyleEntity(
                id = "dramatic",
                name = "حوار درامي",
                description = "مشاهد مشحونة بالعاطفة والصراع الإنساني باللهجة المصرية.",
                systemInstruction = "اكتب حواراً درامياً مصرياً عميقاً يعكس مشاعر التوتر أو الحنين أو المواجهة بصدق لغوي وبعيداً عن المبالغة المفتعلة.",
                temperature = 0.85,
                isCustom = false,
                updatedAt = now
            ),
            WritingStyleEntity(
                id = "social",
                name = "أسلوب السوشيال ميديا",
                description = "منشورات وبوستات وتغريدات مصرية جذابة وإملاء عفوي سريع الانتشار.",
                systemInstruction = "اكتب بأسلوب منصات التواصل الاجتماعي المصرية: جمل قصيرة خاطفة، إملاء عامي عفوي، خطاف بداية قوي، تعبيرات عصرية متداولة، بدون حشو.",
                temperature = 0.95,
                isCustom = false,
                updatedAt = now
            ),
            WritingStyleEntity(
                id = "long_form",
                name = "كتابة إبداعية طويلة",
                description = "نصوص ومقالات وتأملات موسعة متماسكة السياق بالعامية الراقية.",
                systemInstruction = "اكتب نصاً إبداعياً طويلاً ومفصلاً بالعامية المصرية المثقفة، مترابط الفقرات وغني بالصور البلاغية والمفردات الأصيلة بدون تكرار.",
                temperature = 0.85,
                isCustom = false,
                updatedAt = now
            ),
            WritingStyleEntity(
                id = "custom",
                name = "شخصية مخصصة",
                description = "شخصية مرنة قابلة للتخصيص الكامل حسب توجيهاتك.",
                systemInstruction = "اتبع تعليمات المستخدم بدقة بالغة والتزم بالعامية المصرية الأصيلة ونبرة الشخصية المطلوبة طوال النص.",
                temperature = 0.95,
                isCustom = true,
                updatedAt = now
            )
        )
    }

    fun defaultDictionaryEntries(): List<DictionaryEntity> {
        val raw = listOf(
            listOf("مفيش", "vocabulary", "لا يوجد شيء", "مفيش وقت نضيعه النهاردة", "عام"),
            listOf("عشان", "vocabulary", "لأجل / بسبب", "أنا جيت بدري عشان ألحقك", "عام"),
            listOf("دلوقتي", "vocabulary", "الآن / في هذه اللحظة", "يلا بينا نبدأ دلوقتي حالاً", "القاهرة"),
            listOf("ازاي", "vocabulary", "كيف / بأي طريقة", "ازاي قدرت تخلص الشغل بالسرعة دي؟", "عام"),
            listOf("على طول", "expression", "فوراً أو بشكل مستمر", "اطلع على طول وبعدين خش يمين", "القاهرة"),
            listOf("يا سيدي الفاضل", "expression", "صيغة مخاطبة ساخرة أو مهذبة", "يا سيدي الفاضل الموضوع أبسط من كده بكتير", "القاهرة"),
            listOf("ماشي الحال", "expression", "الأمور تسير بشكل مقبول", "الحمد لله كله ماشي الحال", "عام"),
            listOf("فكك", "slang", "اترك الأمر ولا تهتم", "فكك من الحوار ده وركز في اللي جاي", "القاهرة"),
            listOf("رايق", "slang", "هادئ المزاج ومبسوط", "الجو النهاردة رايق على الآخر", "عام"),
            listOf("حوار", "slang", "موضوع طويل أو مشكلة أو قصة", "ده حوار كبير ومحتاج قعدة لوحده", "القاهرة"),
            listOf("مظبوط", "slang", "صحيح أو متقن تماماً", "الشغل طالع مظبوط على الشعرة", "عام"),
            listOf("كده / كدا", "variation", "هكذا (اختلاف إملائي شائع)", "ليه بتعمل كده بس يا صاحبي؟", "عام"),
            listOf("النهارده / النهاردة", "variation", "اليوم (تاء مربوطة أو هاء)", "النهاردة الجو حر جداً في القاهرة", "القاهرة"),
            listOf("عايز / عاوز", "variation", "يريد (تنوع نطق وكتابة)", "عايز أقولك حاجة مهمة قبل ما تمشي", "عام"),
            listOf("هو انت فاكر إيه؟", "structure", "تركيب استفهام استنكاري مصري", "هو انت فاكر إيه؟ الدنيا مش سايبة!", "القاهرة"),
            listOf("يا ريت والله", "structure", "تعبير عن التمني الصادق", "يا ريت والله الموضوع يتم على خير", "عام"),
            listOf("مش كده ولا إيه؟", "conversational", "طلب تأكيد من المستمع", "الكلام ده منطقي، مش كده ولا إيه؟", "عام"),
            listOf("صباح الفل", "conversational", "تحية صباحية مصرية دافئة", "صباح الفل والياسمين عليك يا هندسة", "عام"),
            listOf("تحت أمرك", "conversational", "تعبير عن الاستعداد للمساعدة", "أي خدمة يا غالي أنا تحت أمرك", "عام"),
            listOf("هتلاقي الدنيا تمام", "typing", "اختصار مستقبلي بحرف الهاء مع التطمين", "اصبر شوية وهتلاقي الدنيا تمام", "عام"),
            listOf("بجد ولا بتهزر؟", "typing", "سؤال متداول في الدردشة للتحقق", "استنى بس، إنت بتتكلم بجد ولا بتهزر؟", "عام"),
            listOf("على الله حكايتنا", "contextual", "التوكل مع لمسة دعابة عند الصعوبات", "امتحان بكرة صعب بس على الله حكايتنا", "عام"),
            listOf("الدنيا زحمة موت", "contextual", "وصف الازدحام المروري الشديد", "مخرجتش من الكوبري عشان الدنيا زحمة موت", "القاهرة"),
            listOf("أيوة يا فالح", "contextual", "مخاطبة تهكمية خفيفة", "أيوة يا فالح، وبعد ما نسيت المفتاح هنعمل إيه؟", "عام"),
            listOf("جني / يا سيدي", "regional", "تعابير إسكندرانية (يا سيدي / إيه يا زميلي / فين يابا)", "هاتلي كباية شاي بالنعناع يا زميلي على البحر", "الإسكندرية"),
            listOf("يا بوي / واخد بالك", "regional", "تعابير صعيدية أصيلة للتعجب والتنبيه", "يا بوي على الجمال والجدعنة في البلد دي", "الصعيد"),
            listOf("إزيك يا ريس / يا بلدياتي", "regional", "تحية شعبية دافئة في الدلتا والأقاليم", "إزيك يا بلدياتي أخبار الغيط والشغل إيه؟", "الدلتا")
        )
        return raw.mapIndexed { idx, row ->
            val term = row[0]
            DictionaryEntity(
                id = "seed_${idx + 1}",
                term = term,
                normalizedTerm = ArabicNormalizer.normalizeForSearch(term),
                category = row[1],
                meaning = row[2],
                example = row[3],
                region = row[4],
                source = "core",
                updatedAt = System.currentTimeMillis()
            )
        }
    }
}
