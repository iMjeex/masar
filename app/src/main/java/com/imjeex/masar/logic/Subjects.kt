package com.imjeex.masar.logic

/** Which sign a subject has on its medal, from the name he gave it, in Arabic or English, however he spells it. */
object Subjects {
    /** For a name that says nothing we know: an idea, which suits whatever is learned. */
    const val NEUTRAL = "idea"

    /** One letter for those that are written for one another, no marks, small letters, and only words. */
    fun plain(s: String): String = buildString {
        s.lowercase().forEach { ch -> when (ch) {
            'أ', 'إ', 'آ', 'ٱ' -> append('ا'); 'ى', 'ئ', 'ی' -> append('ي'); 'ة' -> append('ه'); 'ؤ' -> append('و'); 'گ', 'ک' -> append('ك'); 'ڤ' -> append('ف'); 'ء', 'ـ', '\'', '’' -> {}
            '+', '#' -> append(ch); in '\u064B'..'\u0652', '\u0670' -> {}
            else -> append(if (ch.isLetterOrDigit()) ch else ' ')
        } }
    }.split(' ').filter { it.isNotEmpty() }.joinToString(" ")

    /** What a word may be without what is written on to it: "وبالبرمجة" is "برمجه" too. */
    private fun bares(w: String): Set<String> {
        val l = linkedSetOf(w); fun off(x: String, p: String) { if (x.startsWith(p) && x.length - p.length >= 2) l += x.drop(p.length) }
        off(w, "ال"); off(w, "لل"); for (p in listOf("و", "ب", "ل", "ف", "ك")) if (w.startsWith(p) && w.length > 3) { val r = w.drop(1); if (w.length > 4) l += r; off(r, "ال"); if (p == "و") { off(r, "لل"); off(r, "بال") } }
        return l
    }

    private class Key(val icon: String, val words: List<String>, val weight: Int)
    private fun MutableList<Key>.put(icon: String, weight: Int, text: String) = text.split(',').map { plain(it) }.filter { it.isNotEmpty() }.forEach { k -> add(Key(icon, k.split(' ').map { w -> if (w.length > 4 && w.startsWith("ال")) w.drop(2) else w }, weight)) }

    /** 3: the name is of this, whatever else it says. 2: a subject. 1: a word that says something only when nothing else does. */
    private val keys: List<Key> = buildList {
        put("study", 4, "دبلوم, الدبلومه, دبلومة, بكالوريوس, بكلوريوس, باكالوريوس, ماجستير, ماستر, دكتوراه, دكتوراة, جامعة, الجامعه, جامعتي, جامعي, كلية, ثانوي, ثانوية, ثانويه عامه, متوسط, ابتدائي, تحصيلي, قدرات, توجيهي, مرحلة دراسية, ترم, فصل دراسي, سنة تحضيرية, تحضيري, مقرر, diploma, bachelor, bachelors, master, masters, phd, degree, university, college, school, semester, gat, sat, gre, gmat")
        put("study", 1, "دراسة, دراستي, مدرسة, مذاكرة, مذاكره, مراجعة, امتحان, امتحانات, اختبار, اختبارات, اختبارات نهائية, واجب, واجبات, study, exam, exams, homework")
        put("chart", 3, "تحليل البيانات, تحليل بيانات, محلل بيانات, علم البيانات, علوم البيانات, هندسة البيانات, بيانات, داتا, داتا انالسز, داتا اناليسيس, اكسل, اكسيل, ايكسل, إكسِل, excel, exel, excell, power bi, powerbi, باور بي اي, باوربي, باور بي, باور كويري, power query, tableau, تابلو, تابلوه, data analysis, data analytics, data analyst, data science, data, analytics, جداول بيانات, جوجل شيت, قوقل شيت, google sheets, sheets, spreadsheet, pivot, محورية, looker, spss, dashboard, dashboards, داشبورد, لوحات البيانات, تنقيب البيانات, business intelligence, ذكاء الأعمال, ذكاء اعمال")
        put("chart", 3, "statistics")
        put("chart", 2, "احصاء, إحصاء, احصائيات, احصاءات, احصائي, statistics, stats, تحليل, analysis, رسوم بيانية")
        put("code", 3, "برمجة, برمجيات, مبرمج, برمجه تطبيقات, كود, كودينق, كودنق, بايثون, باثون, بايثن, python, جافا, java, جافاسكربت, جافا سكربت, javascript, js, typescript, html, css, php, c++, c#, سي بلس بلس, سي شارب, kotlin, كوتلن, swift, سويفت, flutter, فلاتر, dart, react, رياكت, node, nodejs, sql, اس كيو ال, قواعد البيانات, قاعدة بيانات, mysql, database, databases, coding, code, to code, programming, programmer, developer, software, web development, web dev, تطوير الويب, تطوير ويب, تطوير المواقع, تصميم مواقع, تطوير التطبيقات, تطوير تطبيقات, تطبيقات الجوال, android, اندرويد, git, github, قيت هب, algorithms, خوارزميات, backend, frontend, front end, back end, باك اند, فرونت اند, full stack, فل ستاك, rust, golang, ruby, matlab, ماتلاب, linux, لينكس, no code, wordpress, ووردبريس, وردبريس, سكراتش, scratch, unity, يونتي, unreal, devops, api, apis, vba, ماكرو, macros")
        put("ai", 3, "ذكاء اصطناعي, الذكاء الاصطناعي, ذكاء صناعي, الذكاء الصناعي, تعلم الالة, تعلم آلي, التعلم العميق, روبوت, روبوتات, روبوتكس, هندسة الأوامر, هندسة الاوامر, برومبت, برومبتات, شات جي بي تي, ai, chatgpt, gpt, claude, كلود, gemini, machine learning, deep learning, ml, llm, robotics, robot, robots, prompt, prompt engineering, prompting, اتمتة, أتمتة, automation, n8n, vibe coding, ايجنت, agents")
        put("security", 3, "امن سيبراني, الأمن السيبراني, سيبراني, امن المعلومات, أمن معلومات, امن الشبكات, اختراق, اختبار الاختراق, اختراق اخلاقي, هكر, هاكر, cyber, cybersecurity, cyber security, security, hacking, pentest, penetration testing, security+, ceh, ctf, تشفير, cryptography, تحقيق جنائي رقمي")
        put("network", 3, "شبكات, شبكات الحاسب, سيسكو, ccna, ccnp, network, networks, networking, network+, اتصالات, telecom, سيرفرات, خوادم, حوسبة سحابية, الحوسبة السحابية, كلاود, cloud, aws, azure, انترنت الأشياء, انترنت الاشياء, iot")
        put("computer", 2, "حاسب, الحاسب الالي, حاسب الي, حاسوب, كمبيوتر, كمبيوترات, صيانة الحاسب, هاردوير, computer, computers, hardware, it, تقنية المعلومات, تقنية معلومات, نظم المعلومات, computer science, icdl, windows, ويندوز, وورد, word, office, اوفيس, مايكروسوفت, microsoft, outlook, الكترونيات, إلكترونيات, electronics, اردوينو, arduino, raspberry, معالجات, دوائر الكترونية")
        put("phone", 2, "جوال, صيانة الجوالات, صيانة جوالات, جوالات, mobile, iphone, ايفون, سوشال ميديا, سوشيال ميديا, السوشل ميديا, social media, تواصل اجتماعي, سناب, سناب شات, تيك توك, انستقرام, انستغرام, tiktok, instagram, snapchat")
        put("language", 3, "انجليزي, انقليزي, انكليزي, انجلش, انقلش, إنجليزية, اللغة الانجليزية, انجليزيه, english, ielts, ايلتس, آيلتس, toefl, توفل, step, ستيب, اسباني, اسبانية, الاسبانيه, spanish, español, espanol, فرنسي, فرنسية, french, français, الماني, المانية, german, deutsch, ايطالي, ايطالية, italian, تركي, تركية, turkish, صيني, صينية, chinese, mandarin, ياباني, يابانية, japanese, كوري, كورية, korean, روسي, روسية, russian, برتغالي, برتغالية, portuguese, هندي, هندية, hindi, اوردو, urdu, فارسي, فارسية, persian, عبري, عبرية, hebrew, سويدي, swedish, هولندي, dutch, لاتيني, latin, يوناني, ترجمة, مترجم, translation, translator, duolingo, دولينجو, دولنقو, لغة الاشارة, لغة الإشارة, sign language, linguistics, لسانيات, لغويات, phonetics")
        put("language", 1, "لغة, لغات, اللغه, language, languages, محادثة, محادثه, speaking, قواعد, جرامر, قرامر, grammar, vocabulary, مفردات, نطق, استماع, listening")
        put("arabic", 2, "عربي, عربية, العربيه, لغة عربية, اللغة العربية, لغتي, نحو, النحو, صرف, الصرف, بلاغة, إملاء, املاء, اعراب, إعراب, arabic, فصحى")
        put("quran", 4, "قران, قرآن, قرءان, القران الكريم, تجويد, تحفيظ, حفظ القران, مصحف, تفسير, تلاوة, تلاوه, جزء عم, سورة, سوره, quran, koran, tajweed, tafsir")
        put("quran", 3, "دين, دينية, فقه, اصول الفقه, حديث, احاديث, الحديث, سيرة, سيره, السيرة النبوية, عقيدة, عقيده, توحيد, علوم شرعية, شرعي, شريعة, شريعه, اسلامية, دراسات اسلامية, تربية اسلامية, اسلام, اذكار, أذكار, دعوة, متون, islam, islamic, fiqh, hadith, seerah, aqeedah")
        put("math", 3, "رياضيات, الرياضيات, ماث, جبر, جبر خطي, هندسة رياضية, تفاضل, تكامل, تفاضل وتكامل, حساب مثلثات, مثلثات, كالكولس, حساب ذهني, الحساب الذهني, جدول الضرب, math, maths, mathematics, algebra, calculus, geometry, trigonometry, احتمالات, probability, linear algebra")
        put("math", 1, "حساب, حسابات, ارقام, أرقام")
        put("science", 3, "كيمياء, كيميا, كيمستري, chemistry, chem, مختبر, مختبرات, تحاليل, تحاليل طبية, lab, laboratory, علوم مخبرية")
        put("science", 1, "علوم, العلوم, science, sciences, ابحاث, أبحاث, بحث علمي, البحث العلمي, research, بحث")
        put("physics", 3, "فيزياء, فيزيا, physics, ميكانيكا الكم, quantum, ذرة, ذره, نووي, nuclear, ديناميكا حرارية, thermodynamics, بصريات")
        put("space", 3, "فلك, الفلك, فضاء, الفضاء, نجوم, كواكب, astronomy, space, astrophysics, cosmology, اقمار صناعية, satellites")
        put("biology", 3, "احياء, أحياء, الاحياء, بيولوجي, بيولوجيا, biology, bio, جينات, جينوم, وراثة, وراثه, genetics, dna, احياء دقيقة, ميكروبيولوجي, microbiology, كيمياء حيوية, biochemistry, خلية")
        put("medicine", 3, "طب, الطب, طبي, طبية, طبيب, تمريض, ممرض, nursing, nurse, medicine, medical, تشريح, anatomy, فسيولوجي, فسيولوجيا, physiology, اسنان, أسنان, طب الاسنان, dental, dentistry, جراحة, surgery, اشعة, أشعة, radiology, مصطلحات طبية, علاج طبيعي, physiotherapy, physical therapy, باثولوجي, pathology, usmle, smle, prometric, برومترك, ادارة صحية, صحة عامة, public health, سكري, optometry, ارشاد صحي, بيطري, بيطرة, veterinary")
        put("firstaid", 3, "اسعافات, اسعافات اولية, إسعافات أولية, الاسعافات الاولية, اسعاف, مسعف, انعاش, انعاش قلبي, first aid, cpr, bls, acls, emt, paramedic, طوارئ, emergency")
        put("firstaid", 2, "صحة, الصحه, صحتي, health, wellness, لياقة صحية")
        put("pharmacy", 3, "صيدلة, صيدله, صيدلي, pharmacy, pharmacology, ادوية, أدوية, علم الادوية, drugs")
        put("nutrition", 3, "تغذية, التغذيه, غذاء, صحي, دايت, حمية, nutrition, diet, dietitian, سعرات")
        put("mind", 3, "علم النفس, علم نفس, نفس, نفسي, نفسية, سيكولوجي, سيكولوجية, psychology, psych, ذاكرة, تقوية الذاكرة, memory, تركيز, mental, neuroscience, اعصاب, علاج معرفي سلوكي, سلوك, سلوكي, behavior, لغة الجسد, body language, فراسة, ذكاء عاطفي, الذكاء العاطفي, emotional intelligence")
        put("mind", 1, "تطوير, تنمية, مهارات, skills")
        put("mind", 2, "تطوير الذات, تطوير ذات, تنمية بشرية, تنمية ذاتية, ثقة بالنفس, الثقة بالنفس, فلسفة, فلسفه, philosophy, منطق, logic, تفكير, تفكير ناقد, التفكير النقدي, critical thinking, thinking, عادات, habits, self development, self improvement, انتاجية, إنتاجية, productivity, ادارة الوقت, إدارة الوقت, تنظيم الوقت, time management, علم اجتماع, اجتماع, sociology")
        put("calm", 4, "تأمل, تامل, تنفس, يوقا, يوغا, يوجا, استرخاء, yoga, meditation, mindfulness, breathing, بيلاتس, pilates")
        put("law", 3, "قانون, القانون, قانوني, قانونية, محاماة, محاماه, محامي, انظمة, أنظمة, نظام العمل, حقوق, عدالة, law, legal, lawyer, legislation, مرافعات, عقود, contracts, تحكيم, arbitration, حوكمة, governance, امتثال, compliance")
        put("history", 3, "تاريخ, التاريخ, تاريخي, اثار, آثار, حضارات, حضارة, history, archaeology, انساب, تراث, heritage, متاحف, سياسة, سياسه, علوم سياسية, العلوم السياسية, علاقات دولية, politics, political, diplomacy, دبلوماسية")
        put("globe", 3, "جغرافيا, جغرافية, geography, خرائط, خريطة, gis, نظم المعلومات الجغرافية, جيولوجيا, geology, طقس, ارصاد, مناخ, بيئة, environment, اجتماعيات, دراسات اجتماعية, ثقافة عامة, معلومات عامة, general knowledge")
        put("travel", 3, "سياحة, سياحه, سياحي, مرشد سياحي, tourism, سفر, travel, طيران, طيار, الطيران, aviation, pilot, flying, مضيف, cabin crew, درون, drone, ضيافة, فندقة, hospitality, hotel")
        put("ship", 3, "بحرية, ملاحة, ملاحه, سفن, قوارب, ابحار, marine, sailing, navy, maritime, لوجستيات, لوجستي, لوجستيك, logistics, supply chain, سلاسل الامداد, سلاسل الإمداد, سلسلة الامداد, مشتريات, procurement, مستودعات, warehouse, مخازن, استيراد, تصدير, جمارك, customs, shipping, شحن")
        put("business", 2, "ادارة اعمال, إدارة أعمال, إدارة الأعمال, ادارة, إدارة, اداره, اعمال, أعمال, بزنس, business, management, mba, قيادة, القيادة, leadership, ريادة اعمال, ريادة الأعمال, ريادة, startup, startups, entrepreneurship, استراتيجية, strategy, اداري, سكرتارية, سكرتير, مكاتب, وظيفة, مقابلة وظيفية, مقابلات, cv, resume, job, interview, career, تفاوض, negotiation, استشارات, consulting, تخطيط, planning")
        put("business", 3, "سيرة ذاتية, السيرة الذاتية")
        put("people", 3, "موارد بشرية, الموارد البشرية, موارد بشريه, hr, human resources, توظيف, recruitment, شؤون الموظفين, خدمة العملاء, خدمة عملاء, customer service, خدمة اجتماعية, الخدمة الاجتماعية, social work, تطوع, volunteering, مهارات التواصل, مهارات الاتصال, communication, communication skills, علاقات عامة, public relations, بناء فريق, team building")
        put("marketing", 3, "تسويق, التسويق, تسويقي, تسويق رقمي, تسويق الكتروني, ماركتنق, ماركتنج, marketing, digital marketing, اعلانات, إعلانات, اعلان, ads, advertising, seo, سيو, branding, براند, علامة تجارية, ميديا باير, media buying, growth, copywriting, كتابة اعلانية, كوبي رايتنق")
        put("shop", 3, "مبيعات, المبيعات, بيع, sales, selling, تجارة, التجاره, تجارة الكترونية, التجارة الإلكترونية, متجر, متجر الكتروني, متاجر, سلة, shopify, شوبيفاي, دروب شيبنق, دروبشيبينغ, dropshipping, امازون, amazon, amazon fba, kdp, ecommerce, e commerce, commerce, retail, trade")
        put("invest", 3, "استثمار, الاستثمار, اسهم, أسهم, الاسهم, بورصة, البورصة, تداول, التداول, فوركس, forex, trading, stocks, stock market, investing, investment, كريبتو, عملات رقمية, بيتكوين, crypto, bitcoin, blockchain, تحليل فني, التحليل الفني, تحليل اساسي, صناديق, عقار, عقارات, العقار, عقاري, تقييم عقاري, real estate, cfa")
        put("calc", 3, "محاسبة, المحاسبه, محاسب, محاسبيه, accounting, accountant, accounts, bookkeeping, مسك دفاتر, تدقيق, مراجعة حسابات, audit, auditing, ضريبة, ضرائب, زكاة, ضريبة القيمة المضافة, tax, vat, socpa, cma, cpa, تكاليف, cost accounting, قوائم مالية, ifrs, قيود")
        put("money", 2, "مالية, الماليه, مالي, تمويل, finance, financial, fintech, فنتك, اقتصاد, الاقتصاد, economics, economy, بنوك, بنك, مصرفية, banking, bank, ميزانية, budgeting, ادخار, saving, ادارة مالية, فلوس, نقود, تأمين, تامين, insurance, وعي مالي, الثقافة المالية")
        put("money", 3, "تحليل مالي, التحليل المالي, financial analysis, نمذجة مالية")
        put("project", 3, "ادارة المشاريع, إدارة المشاريع, ادارة مشاريع, ادارة المشروعات, مشاريع, pmp, project management, project, projects, capm, prince2, agile, اجايل, أجايل, scrum, سكرم, jira, كانبان, kanban, ادارة منتجات, ادارة المنتجات, product management, product manager, عمليات, operations")
        put("quality", 3, "جودة, الجودة, الجوده, quality, qa, qc, iso, ايزو, six sigma, سكس سيجما, سته سيجما, lean, مخاطر, ادارة المخاطر, risk, risk management, سلامة, السلامة, سلامة مهنية, الامن والسلامة, صحة وسلامة مهنية, osha, اوشا, أوشا, nebosh, نيبوش, safety, hse, حراسات, حراسات امنية, امن وحراسة, عسكري, عسكرية, military, شرطة, police")
        put("design", 3, "تصميم, التصميم, تصاميم, مصمم, ديزاين, design, designer, graphic design, جرافيك, جرافكس, قرافيك, قرافكس, graphic, graphics, فوتوشوب, photoshop, اليستريتور, الستريتور, illustrator, انديزاين, indesign, فيجما, فيقما, figma, كانفا, canva, ui, ux, ui ux, uiux, واجهات, واجهات المستخدم, تجربة المستخدم, تجربة مستخدم, رسم, الرسم, رسم رقمي, drawing, sketching, painting, تلوين, الوان, ألوان, art, arts, بروكريت, procreate, خزف, فخار, pottery, نحت, sculpture, ديكور, تصميم داخلي, interior design, interior, بلندر, blender, 3d, ثري دي, نمذجة, مايا, maya, cinema 4d, logo, شعارات")
        put("design", 1, "فن, فنون, الفنون")
        put("write", 3, "كتابة, كتابه, الكتابة, كتابة المحتوى, كتابة محتوى, محتوى, صناعة المحتوى, writing, writer, content writing, content, خط, الخط, خط عربي, الخط العربي, خط الرقعة, رقعة, نسخ, خطاط, calligraphy, handwriting, تحسين الخط, تأليف, تاليف, رواية كتابة, سيناريو, screenwriting, صحافة, صحافه, journalism, blogging, تدوين, مدونة, طباعة, سرعة الكتابة, typing")
        put("book", 2, "قراءة, قراءه, القراءة, القراءه, كتب, كتاب, مطالعة, reading, books, book, قراءة سريعة, القراءة السريعة, speed reading, رواية, روايات, novel, novels, ادب, أدب, الادب, literature, شعر, الشعر, poetry, مكتبات, نقد ادبي, ثقافة, ملخصات كتب")
        put("teach", 3, "تدريس, التدريس, معلم, معلمة, تربوي, رخصة مهنية, الرخصة المهنية, رخصة المعلم, teaching, teacher, education, pedagogy, تدريب مدربين, تدريب المدربين, مدرب, tot, trainer, عروض تقديمية, العروض التقديمية, باوربوينت, باور بوينت, بوربوينت, powerpoint, presentation, presentations, صعوبات تعلم, صعوبات التعلم, تربية خاصة")
        put("teach", 1, "تعليم, التعليم, تربية, التربيه, عرض, عروض")
        put("mic", 3, "القاء, إلقاء, الالقاء, خطابة, خطابه, فن الخطابة, التحدث أمام الجمهور, public speaking, تقديم, مذيع, بودكاست, podcast, podcasting, اذاعة, تعليق صوتي, التعليق الصوتي, voice over, voiceover, دوبلاج, غناء, singing, toastmasters, اعلام, إعلام, الاعلام, media, فن الكلام, كوميديا, انشاد")
        put("video", 3, "مونتاج, مونتير, المونتاج, فيديو, فيديوهات, video, videos, video editing, editing, بريمير, premiere, افتر افكت, افترافكت, after effects, دافنشي, davinci, davinci resolve, capcut, كاب كات, كابكات, final cut, يوتيوب, youtube, موشن, موشن جرافيك, موشن قرافيك, motion, motion graphics, انيميشن, أنيميشن, animation, اخراج, سينما, افلام, صناعة الافلام, filmmaking, film, cinema, ستريم, streaming, تمثيل, مسرح, acting, theater")
        put("camera", 3, "تصوير, التصوير, مصور, تصوير فوتوغرافي, فوتوغرافي, photography, photographer, camera, كاميرا, لايت روم, lightroom")
        put("music", 3, "موسيقى, موسيقي, الموسيقى, عزف, عود, بيانو, جيتار, قيتار, كمان, ناي, music, piano, guitar, violin, oud, drums, طبل, درامز, انتاج موسيقي, ableton, fl studio, dj, هندسة صوتية, sound design, صوتيات")
        put("electric", 3, "كهرباء, كهربا, الكهربا, كهربائي, كهربائية, هندسة كهربائية, تمديدات, تمديدات كهربائية, electric, electrical, electrician, electricity, طاقة شمسية, الطاقة الشمسية, طاقه شمسيه, solar, طاقة, energy, plc, بي ال سي, تحكم الي, تحكم آلي, تحكم, control, scada, محركات كهربائية, لوحات كهربائية, renewable")
        put("tools", 3, "ميكانيكا, ميكانيكي, ميكانيكية, هندسة ميكانيكية, mechanical, mechanic, mechanics, صيانة, صيانه, maintenance, تكييف, تبريد, تكييف وتبريد, hvac, سباكة, سباكه, سباك, plumbing, لحام, welding, خراطة, cnc, الات دقيقة, آلات دقيقة, الات, ميكاترونكس, mechatronics, اصلاح, تصليح, repair, solidworks, سوليدوركس, سوليد ورك, طباعة ثلاثية الابعاد, 3d printing, نفط, بترول, petroleum, oil")
        put("tools", 1, "هندسة, الهندسة, هندسه, مهندس, engineering, engineer, ورشة, حرف, يدوي, فني, تقني")
        put("wood", 3, "نجارة, نجاره, نجار, خشب, اعمال خشبية, carpentry, woodworking, wood, حرف يدوية, اعمال يدوية, أشغال يدوية, اشغال يدوية, crafts, craft, diy, handmade, دهان, دهانات")
        put("build", 3, "بناء, البناء, مقاولات, مقاول, مدني, مدنية, هندسة مدنية, civil, civil engineering, construction, اوتوكاد, أوتوكاد, اتوكاد, autocad, ريفيت, revit, bim, معماري, معمارية, هندسة معمارية, عمارة, architecture, architect, مساحة, surveying, sketchup, سكتش اب, انشائي, structural, etabs, primavera, بريمافيرا, تخطيط عمراني")
        put("car", 3, "سواقة, سواقه, تعلم القيادة, رخصة قيادة, رخصة القيادة, قيادة السيارة, قيادة سيارات, driving, driver, سيارات, سيارة, السياره, car, cars, automotive, ميكانيكا سيارات, ميكانيكا السيارات, كهرباء سيارات, صيانة السيارات, صيانة سيارات, شاحنات, نقل ثقيل")
        put("sew", 3, "خياطة, خياطه, الخياطه, تفصيل, تطريز, كروشيه, كروشيية, تريكو, sewing, tailoring, knitting, crochet, embroidery, ازياء, أزياء, تصميم ازياء, تصميم الازياء, تصميم أزياء, fashion, fashion design, حلاقة, حلاقه, barber, تجميل, ميك اب, مكياج, makeup, beauty, عناية بالبشرة, skincare, تصفيف, hair, اظافر")
        put("cook", 3, "طبخ, الطبخ, طباخ, طبخات, مطبخ, cooking, cook, chef, شيف, فنون الطهي, طهي, الطهي, culinary, شوي, مشويات, bbq, اكل, أكل, food, وصفات, recipes, معجنات")
        put("cake", 3, "حلا, حلويات, حلى, كيك, الكيك, خبز, مخبوزات, baking, bakery, cake, cakes, pastry, desserts, شوكولاتة, sourdough")
        put("coffee", 3, "قهوة, قهوه, القهوة, باريستا, barista, coffee, لاتيه, لاتيه ارت, latte art, اسبريسو, espresso, تحميص, شاي, tea")
        put("gym", 3, "رياضة, رياضه, الرياضه, جيم, حديد, كمال اجسام, كمال الأجسام, كروس فت, كروسفت, crossfit, gym, fitness, workout, sport, sports, exercise, bodybuilding, تمارين, تمرين, لياقة, لياقه, مدرب شخصي, personal trainer, personal training, calisthenics, كالسثنكس, دفاع عن النفس, الدفاع عن النفس, كاراتيه, كاراتيه, تايكوندو, تايكواندو, جودو, جوجيتسو, ملاكمة, ملاكمه, بوكس, boxing, karate, taekwondo, judo, jiu jitsu, mma, مصارعة, martial arts, kickboxing, جمباز, gymnastics, رماية, archery, powerlifting, اطالة, stretching")
        put("gym", 1, "نادي, النادي")
        put("walk", 3, "مشي, المشي, جري, ركض, هرولة, هايك, هايكنق, hiking, running, run, walking, jogging, marathon, ماراثون, تسلق, climbing")
        put("bike", 3, "دراجة, دراجات, دراجه, سيكل, سياكل, cycling, bike, biking, bicycle, دباب, دبابات, motorcycle")
        put("swim", 3, "سباحة, سباحه, السباحه, غوص, الغوص, غطس, swimming, swim, diving, scuba, freediving, انقاذ مائي, lifeguard, surfing")
        put("ball", 3, "كرة, كره, كورة, كوره, كرة قدم, كرة القدم, كرة سلة, كرة السلة, كرة طائرة, كرة يد, football, soccer, basketball, volleyball, handball, تنس, tennis, بادل, padel, بلياردو, بولينج, bowling, badminton, تحكيم رياضي, golf, قولف, جولف, baseball, table tennis")
        put("horse", 3, "فروسية, فروسيه, ركوب الخيل, خيل, خيول, horse, riding, equestrian, حيوانات, الحيوانات, animals, تربية الحيوانات, تربية حيوانات, تدريب كلاب, كلاب, قطط, طيور, صقور, صقارة, dogs, cats, birds, ابل, نحل")
        put("plant", 3, "زراعة, زراعه, الزراعه, زراعي, زراعية, بستنة, بستنه, نباتات, نبات, حديقة, تنسيق حدائق, farming, agriculture, gardening, garden, plants, botany, landscaping, نخيل, تنسيق زهور, تنسيق الزهور, ورد, زهور, flowers, floristry")
        put("game", 3, "العاب, ألعاب, الالعاب, العاب فيديو, تطوير الالعاب, تطوير ألعاب, صناعة الالعاب, برمجة الالعاب, برمجة العاب, gaming, games, game, game development, game dev, game design, esports, بلايستيشن, playstation, xbox, روبلوكس, roblox")
        put("puzzle", 3, "شطرنج, الشطرنج, chess, روبيك, rubik, rubiks, سودوكو, sudoku, بلوت, بلوته, baloot, الغاز, ألغاز, puzzles, puzzle, كوتشينة, poker")
        put("family", 3, "تربية الاطفال, تربية اطفال, تربية الأطفال, تربية الابناء, تربية الأبناء, تربية ابناء, طفولة, طفوله, اطفال, أطفال, رياض اطفال, رياض الأطفال, طفولة مبكرة, parenting, kids, children, childhood, early childhood, baby, زواج, الزواج, علاقات, العلاقات, علاقات زوجية, اسرة, أسرة, اسري, family, marriage, relationships, relationship, ارشاد اسري")
        put("home", 2, "تدبير منزلي, اقتصاد منزلي, ترتيب البيت, تنظيم البيت, تنظيف, home, housekeeping, organizing")
    }
    private val byFirst: Map<String, List<Key>> = keys.groupBy { it.words[0] }
    private val single: List<Key> = keys.filter { it.words.size == 1 && it.words[0].length >= 5 }

    /** A word stands for a key: the same, or going on after it ("برمجيات", "designers") when the key is long enough to be sure. */
    private fun fits(w: String, k: String) = w == k || k.length >= 5 && w.length in k.length + 1..k.length + 3 && w.startsWith(k) && !(k.length < 6 && w.length > k.length + 2)
    private fun near(a: String, b: String): Boolean {     // one letter wrong, missing, too many, or two that changed places
        if (a == b) return true; if (kotlin.math.abs(a.length - b.length) > 1 || a[0] != b[0]) return false
        var i = 0; while (i < a.length && i < b.length && a[i] == b[i]) i++
        val x = a.drop(i); val y = b.drop(i)
        return if (a.length == b.length) x.drop(1) == y.drop(1) || x.length > 1 && x[0] == y[1] && x[1] == y[0] && x.drop(2) == y.drop(2) else if (a.length > b.length) x.drop(1) == y else x == y.drop(1)
    }

    /** The sign for [name], or null when it says nothing we know. */
    fun known(name: String): String? {
        val words = plain(name).split(' ').filter { it.isNotEmpty() }; if (words.isEmpty()) return null; val forms = words.map(::bares)
        var best: Key? = null; var most = 0
        fun offer(k: Key, at: Int, exact: Boolean) { val s = k.weight * 1000 + k.words.size * 300 + minOf(k.words.sumOf { it.length }, 20) * 4 + (if (exact) 40 else 0) - at * 30; if (s > most) { most = s; best = k } }
        forms.forEachIndexed { i, f ->
            for (w in f) { byFirst[w]?.forEach { k -> if (k.words.size <= words.size - i && k.words.indices.all { j -> j == 0 || k.words[j] in forms[i + j] }) offer(k, i, true) } }
            single.forEach { k -> if (f.any { fits(it, k.words[0]) }) offer(k, i, false) }
        }
        if (best == null) forms.forEachIndexed { i, f -> single.forEach { k -> if (f.any { it.length >= 5 && near(it, k.words[0]) }) offer(k, i, false) } }
        return best?.icon
    }
    fun icon(name: String): String = known(name) ?: NEUTRAL
}
