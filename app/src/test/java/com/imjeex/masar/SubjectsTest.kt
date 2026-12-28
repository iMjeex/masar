package com.imjeex.masar

import com.imjeex.masar.logic.Subjects
import org.junit.Assert.assertEquals
import org.junit.Test

/** What people call what they learn, in Arabic and English, well spelled and not, and the sign each should have. */
class SubjectsTest {
    private val names = """
study|دبلوم إدارة أعمال;الدبلوم;مراجعة الدبلوم;دبلوم;بكالوريوس محاسبة;جامعة الملك فيصل;ماجستير;قدرات;تحصيلي;القدرات العامة;اختبار نهائي;مذاكرة;الثانوية العامة;MBA degree;University;SAT;ترم أول;كلية التقنية
chart|تحليل البيانات;تحليل بيانات;كورس تحليل البيانات;احتراف إكسل;إكسل;اكسل;الاكسل;ايكسل;Excel;EXCEL متقدم;power BI;powerBi;PowerBI;Power bi;باور بي آي;باور بي اي;Tableau;دورة تحليل البيانات من قوقل;Google Data Analytics;Data Analysis;data science;علم البيانات;الإحصاء;إحصاء;SPSS;داشبورد اكسل;معادلات الإكسل;Google Sheets;محلل بيانات;Pivot tables;بالإكسل
code|برمجة;البرمجة;برمجه;تعلم البرمجة;بايثون;Python;python للمبتدئين;لغة بايثون;جافا سكربت;JavaScript;C++;C#;SQL;قواعد البيانات;Kotlin;تطوير تطبيقات;تطوير المواقع;تطبيقات الجوال;HTML;HTML و CSS;Flutter;Git;برمجيات;مبرمج;Web Development;تصميم المواقع;Unity
ai|ذكاء اصطناعي;الذكاء الاصطناعي;الذكاء الإصطناعي;AI;ChatGPT;Claude;كلود;تعلم الآلة;Machine Learning;هندسة الأوامر;الأتمتة;أتمتة n8n;Prompt Engineering;روبوتات
security|أمن سيبراني;الأمن السيبراني;امن سيبراني;سيبراني;Cyber Security;cybersecurity;اختبار الاختراق;أمن المعلومات;CEH
network|شبكات;الشبكات;CCNA;سيسكو;AWS;Cloud;الحوسبة السحابية;Network+
computer|حاسب;الحاسب الآلي;كمبيوتر;ICDL;وورد;تقنية المعلومات;أردوينو;إلكترونيات;Arduino
language|إنجليزي;انجليزي;الانجليزي;اللغة الإنجليزية;انقليزي;الانقلش;English;english speaking;محادثة إنجليزي;الإنجليزية;IELTS;ايلتس;آيلتس;STEP;ستيب;اسباني;الإسبانية;اللغة الاسبانية;Spanish;فرنسي;ألماني;تركي;كوري;ياباني;لغة جديدة;ترجمة;Duolingo;قرامر
arabic|لغة عربية;اللغة العربية;النحو;نحو وصرف;إملاء;البلاغة
quran|قرآن;القرآن;القران الكريم;حفظ القرآن;تحفيظ;التجويد;تجويد;تفسير;فقه;الحديث;السيرة النبوية;علوم شرعية;سورة البقرة;الأذكار;Quran;جزء عم;مراجعة القرآن;دراسات إسلامية
math|رياضيات;الرياضيات;رياضيات ٣;Math;حساب ذهني;تفاضل وتكامل;الجبر;Calculus;جبر خطي
science|كيمياء;الكيمياء;علوم;Chemistry;مختبرات طبية;تحاليل طبية
physics|فيزياء;الفيزياء;Physics
space|فلك;علم الفلك;الفضاء;Astronomy
biology|أحياء;الأحياء;Biology;وراثة;Genetics
medicine|طب;الطب;تمريض;التمريض;أسنان;طب أسنان;تشريح;Anatomy;Nursing;علاج طبيعي;مصطلحات طبية
firstaid|إسعافات أولية;الاسعافات الأولية;First Aid;BLS;CPR
pharmacy|صيدلة;الصيدلة;علم الأدوية;Pharmacy
nutrition|تغذية;التغذية العلاجية;Nutrition
mind|علم النفس;علم نفس;Psychology;تطوير الذات;تطوير ذات;ذكاء عاطفي;فلسفة;إدارة الوقت;لغة الجسد;التفكير الناقد;تقوية الذاكرة
calm|تأمل;يوغا;يوقا;Yoga;تمارين التنفس;Meditation
law|قانون;القانون;أنظمة;محاماة;Law;نظام العمل;القانون التجاري
history|تاريخ;التاريخ;تاريخ السعودية;History;علوم سياسية;آثار
globe|جغرافيا;الجغرافيا;GIS;معلومات عامة;الاجتماعيات
travel|سياحة;إرشاد سياحي;طيران;Aviation;درون
ship|سلاسل الإمداد;لوجستيات;Supply Chain;المشتريات;Logistics
business|إدارة أعمال;إدارة الأعمال;ادارة;Business;القيادة;ريادة الأعمال;مهارات القيادة;MBA;سيرة ذاتية
people|موارد بشرية;الموارد البشرية;HR;خدمة العملاء;علاقات عامة;مهارات التواصل
marketing|تسويق;التسويق;تسويق رقمي;التسويق الإلكتروني;Digital Marketing;إعلانات قوقل;SEO;براندنق وتسويق
shop|مبيعات;التجارة الإلكترونية;متجر سلة;دروب شيبنق;Amazon FBA;أمازون KDP;Sales
invest|أسهم;الأسهم;تداول;التداول;استثمار;الاستثمار في الأسهم;Forex;فوركس;تحليل فني;Trading;عقار;Crypto
calc|محاسبة;المحاسبة;مبادئ المحاسبة;محاسبة مالية;Accounting;ضريبة القيمة المضافة;CMA;التدقيق
money|اقتصاد;الاقتصاد;مالية;الإدارة المالية;Finance;الاقتصاد الجزئي;Economics;وعي مالي;البنوك
project|إدارة المشاريع;ادارة مشاريع;PMP;Agile;Scrum;Project Management
quality|الجودة;إدارة الجودة;Six Sigma;السلامة المهنية;OSHA;أوشا;ISO 9001;نيبوش
design|تصميم;التصميم;تصميم جرافيك;فوتوشوب;الفوتوشوب;Photoshop;فيجما;Figma;UI/UX;UX;تجربة المستخدم;واجهات المستخدم;رسم;الرسم;Drawing;بلندر;Blender;تصميم داخلي;ديكور;Canva;رسم رقمي;Google UX Design
write|كتابة;الكتابة;كتابة المحتوى;خط عربي;الخط العربي;Creative Writing;سيناريو;سرعة الكتابة
book|قراءة;القراءة;Reading;روايات;الأدب;قراءة كتب
teach|تدريس;الرخصة المهنية;باوربوينت;PowerPoint;العروض التقديمية;تدريب المدربين;Teaching;تربية خاصة
mic|فن الإلقاء;إلقاء;Public Speaking;بودكاست;التعليق الصوتي;خطابة
video|مونتاج;المونتاج;بريمير;Premiere Pro;After Effects;موشن جرافيك;Motion Graphics;يوتيوب;Video Editing;كاب كات;أنيميشن
camera|تصوير;التصوير;تصوير منتجات;Photography;لايت روم
music|عزف عود;بيانو;جيتار;Piano;موسيقى
electric|كهرباء;الكهرباء;كهربا;هندسة كهربائية;تمديدات كهربائية;PLC;الطاقة الشمسية;تحكم آلي;Electrical Engineering
tools|ميكانيكا;صيانة;تكييف وتبريد;سباكة;لحام;آلات دقيقة;SolidWorks;هندسة;هندسة ميكانيكية;Engineering;آلات دقيقة وتحكم
wood|نجارة;أعمال يدوية;DIY
build|أوتوكاد;AutoCAD;هندسة مدنية;معماري;Revit;مقاولات
car|تعلم السواقة;سواقة;رخصة القيادة;ميكانيكا السيارات;كهرباء السيارات
sew|خياطة;الكروشيه;تصميم أزياء;مكياج;حلاقة
cook|طبخ;الطبخ;Cooking;فنون الطهي
cake|حلويات;كيك;Baking;مخبوزات
coffee|قهوة مختصة;باريستا;القهوة;Latte Art
gym|رياضة;الرياضة;رياضه;جيم;النادي;كمال أجسام;Gym;كراتيه;ملاكمة;تمارين منزلية;الدفاع عن النفس;لياقة;كروس فت;Fitness
walk|مشي;المشي;جري;Running;هايكنق;ركض
bike|دراجات;سيكل
swim|سباحة;تعلم السباحة;Swimming;غوص
ball|كرة قدم;كرة القدم;تنس;بادل;Football;كورة
horse|ركوب الخيل;فروسية;تربية الصقور
plant|زراعة;الزراعة المنزلية;Gardening;تنسيق الزهور
game|تطوير الألعاب;برمجة ألعاب;Roblox;ألعاب
puzzle|شطرنج;Chess;بلوت
family|تربية الأطفال;رياض أطفال;Parenting
idea|abc;كورس جديد;xyz 12;هواية;دورة;مجال;سسس;الموضوع الأول;Test;٣٣;course 1
car|تعليم السواقة
cook|فن الطبخ
business|فن التفاوض
book|نادي القراءة
money|التحليل المالي;إدارة مالية شخصية
code|لغات البرمجة;learn to code;Front-end;برمحة;Pyton;هندسة برمجيات
language|انجلزي;نطق الانجليزي
chart|Exel;كورس اكسيل;Business Statistics
math|ريضيات
design|Photoshp;فن الرسم
quran|حفظ سورة الكهف;ثقافة إسلامية
people|مهارات الاتصال
idea|سوالف
video|المونتاج بالجوال
camera|تصوير الجوال
ai|تعلم الالة
"""
    @Test fun everyNameHasItsSign() {
        val wrong = names.trim().lines().flatMap { l -> val (sign, all) = l.split("|"); all.split(";").filter { Subjects.icon(it) != sign }.map { "$it: ${Subjects.icon(it)}, not $sign" } }
        assertEquals("", wrong.joinToString("\n"))
    }
    @Test fun everySignCanBeDrawn() { val drawn = com.imjeex.masar.ui.courseIcons.map { it.first }.toSet(); names.trim().lines().map { it.substringBefore("|") }.forEach { assertEquals(it, true, it in drawn) } }
    @Test fun theSameHoweverItIsSpelled() { assertEquals(Subjects.icon("الإحصاء"), Subjects.icon("احصاء")); assertEquals("ليل", Subjects.plain("لـيـل")); assertEquals("idea", Subjects.icon("   ")); assertEquals("idea", Subjects.icon("😀")) }
}
