package com.example.ui.guide

import androidx.compose.runtime.Composable

@Composable
internal fun DevanagariRegColsManual() = DevanagariManualView(
    DevTabManual(
        tabTitle = "रजिस्टर कॉलम (Reg Cols) — संपूर्ण गाइड",
        location = "Customize → Reg Cols",
        howItWorks = "इसमें दो हिस्से हैं: (1) बिल्ट-इन 8 Register कॉलम (CB, ट्रिपिंग, BD, SD, RO, कुल RO सहित, कुल RO छोड़कर, उपयोगी आपूर्ति) जो अब लाइव इंजन से जुड़े हैं, और (2) आपके बनाए नए Custom Register Columns जो अपनी खुद की गणना कर सकते हैं।",
        connections = "Register टेबल → Register Highlights → PDF Export → Text Tpl (Register सोर्स) और Tokens (Register)।",
        topics = listOf(
            DevTopicBlock(
                title = "1. बिल्ट-इन Register कॉलम की लाइव सेटिंग्स (Format / Override / Rules)",
                badge = "लाइव इंजन कनेक्टेड + Safety",
                options = listOf(
                    DevOptionDetail("Header Label / Group Title / Sub Labels (Se, Tak, Dur)", "हेडर का नाम बदलें — यह Headers टैब के साथ ऑटो-सिंक रहता है।", "'ट्रिपिंग' को 'Trip' लिख सकते हैं।"),
                    DevOptionDetail("Format (RAW / HHMM / DOT / MINUTES)", "सिर्फ अवधि (dur) और totals पर लगता है। CB नंबर का डिफ़ॉल्ट RAW है और उस पर कभी टाइम फॉर्मेट नहीं लगता।", "0015 → HHMM: 0015, DOT: 0.15, MINUTES: 15। 2355 → DOT: 23.55।"),
                    DevOptionDetail("Static Override / {token}", "फाइनल आउटपुट को किसी टेक्स्ट, रो टोकन ({value}, {cb}, {feeder}, {tripDur}, {totalWithRo}, {usefulSupply}) या Custom {token} से बदलें।", "'{value}m' → '0015m'। 'NIL' और '-' सुरक्षित रहते हैं।"),
                    DevOptionDetail("Conditioning Rules (IF / ELSE IF)", "शर्त मैच होने पर सेल की वैल्यू बदलें (पहला मैच नियम जीतता है)।", "अगर tripDur > 0030 → 'ALERT' या Custom Token।")
                ),
                tip = "Safety: ट्रिपिंग/BD/SD/RO के clock time (se/tak), 'NIL', '-' और CB नंबर कभी खराब फॉर्मेट में नहीं बदलते।"
            ),
            DevTopicBlock(
                title = "2. नए Custom Register Columns (अपनी खुद की गणना)",
                badge = "SUM / COUNT / SUBTRACT / STATIC",
                options = listOf(
                    DevOptionDetail("Scope (PER_FEEDER / PER_ROW)", "PER_FEEDER पूरे फीडर की एक टोटल वैल्यू देता है; PER_ROW हर पंक्ति की अलग गणना।", "कुल मासिक/दैनिक TR संख्या के लिए PER_FEEDER।"),
                    DevOptionDetail("Types और Subtract Types", "किन घटनाओं को जोड़ें (जैसे TR, BD) और किनको घटाएँ (जैसे JB या RO)।", "Types=[TR, BD], Subtract=[RO] → नेट दोष समय।"),
                    DevOptionDetail("Operation (SUM_DURATION / COUNT / STATIC)", "अवधि जोड़ें, गिनती गिनें, या Static Text/{token} दिखाएँ।", "STATIC = '{fd_rem_1}' → Register के अंदर सीधे रिमार्क!")
                )
            )
        )
    )
)

@Composable
internal fun DevanagariExtra33KvManual() = DevanagariManualView(
    DevTabManual(
        tabTitle = "33 kV Cols और Extra Cols — संपूर्ण गाइड",
        location = "Customize → 33kV Cols और Customize → Extra Cols",
        howItWorks = "33kV Cols से 33 kV रिपोर्ट के 7 बिल्ट-इन कॉलम कंट्रोल होते हैं (हेडर, चौड़ाई, फॉर्मेट, ओवरराइड, नियम)। Extra Cols से Events, Feeders या 33 kV रिपोर्ट में अपने नए कॉलम (टेक्स्ट, नंबर, ड्रॉपडाउन, चेकबॉक्स या फॉर्मूला) जोड़े जाते हैं।",
        connections = "33 kV Report / Events / Feeders टेबल → Highlights → Text Tpl (इन कॉलम के ID प्लेसहोल्डर लाइव चलते हैं!) → PDF Export।",
        topics = listOf(
            DevTopicBlock(
                title = "1. 33kV Cols (बिल्ट-इन 7 कॉलम)",
                badge = "लाइव आउटपुट कंट्रोल",
                options = listOf(
                    DevOptionDetail("Alignment (Left / Center / Right) & Width dp", "कॉलम की चौड़ाई और लिखावट की दिशा सेट करें।", "Actual Supply को Center और Remarks को Left।"),
                    DevOptionDetail("Display Format (RAW / HHMM / DOT / MINUTES)", "समय/सप्लाई वैल्यू को जिस रूप में दिखाना हो चुनें। टेक्स्ट पर कोई असर नहीं पड़ता।", "Actual Supply में HHMM चुनने पर 23.55 की जगह 2355 दिखेगा!"),
                    DevOptionDetail("Value Override / Template + Default Value", "{value}, {scheduledSupply}, {actualSupply}, {compensated}, {reason}, {remarks} या कोई {token} भरें। खाली होने पर Default वैल्यू दिखती है।", "'{value} hrs' या '{my_supply_token}'।"),
                    DevOptionDetail("Conditioning Rules (IF / ELSE IF)", "किसी कंडीशन (जैसे actualSupply < 20) पर आउटपुट बदलें।", "Low supply होने पर 'CHECK' दिखाएँ।")
                )
            ),
            DevTopicBlock(
                title = "2. Extra Cols (Events / Feeders / 33 kV में नए कॉलम)",
                badge = "5 तरह के कॉलम",
                options = listOf(
                    DevOptionDetail("TEXT / NUMBER / CHECKBOX / DROPDOWN", "अपनी जरूरत के हिसाब से टाइप करने, टिक करने या लिस्ट से चुनने वाला कॉलम।", "Events में 'Permit No' (TEXT), Feeders में 'Max Load' (TEXT)।"),
                    DevOptionDetail("CALCULATED (ऑटो गणना कॉलम)", "दो कॉलम का अंतर (Time Diff), गणित (+ − × ÷), शब्द जोड़ना (Join), या किसी Token से गणना।", "Tak − Se निकालना या '{feederDisplay} - {load_token}' जोड़ना।"),
                    DevOptionDetail("Conditioning Rules + Validation", "Required, Min/Max, Regex और IF/ELSE IF नियम हर Extra Column पर भी चलते हैं।", "Load > 200 होने पर 'OVERLOAD' दिखेगा।")
                )
            )
        )
    )
)

@Composable
internal fun DevanagariHighlightsManual() = DevanagariManualView(
    DevTabManual(
        tabTitle = "हाइलाइट्स (Highlights) — संपूर्ण गाइड",
        location = "Customize → Highlights",
        howItWorks = "शर्त पूरी होने पर पूरी पंक्ति (Row) को लाल, पीला (Amber), हरा या नीले रंग से हाईलाइट करता है—ताकि बड़ी लॉगबुक में गंभीर दोष या खास फीडर एक नज़र में दिख जाएँ।",
        connections = "Events, Feeders, Register और 33 kV Report चारों टैब पर अलग-अलग नियम बन सकते हैं। Events में 'Count as Error' ON करने से वह Row सीधे Error Count में जुड़ती है!",
        topics = listOf(
            DevTopicBlock(
                title = "1. नियम के हर ऑप्शन और कॉम्बिनेशन",
                badge = "4 रंग + AND / OR + Error गिनती",
                options = listOf(
                    DevOptionDetail("Color (RED / AMBER / GREEN / BLUE)", "महत्व के हिसाब से पंक्ति का रंग चुनें।", "गंभीर BD → RED, लंबी SD → AMBER, नॉर्मल → GREEN।"),
                    DevOptionDetail("Join (AND / OR)", "AND में सारी शर्तें पूरी होनी ज़रूरी हैं; OR में कोई एक शर्त पूरी होने पर रंग लग जाएगा।", "Type=BD AND Dur > 0030 → RED। Type=BD OR Type=TRBD → AMBER।"),
                    DevOptionDetail("Count as Error (सिर्फ Events)", "ON करने पर मैच हुई पंक्ति Error मानी जाती है और एक्सपोर्ट से पहले चेतावनी मिलती है।", "3 घंटे से लंबा बिना कारण SD → लाल + Error Count +1।"),
                    DevOptionDetail("संदेश (Message)", "हाइलाइट होने का कारण नोट में जुड़ता है।", "'लंबा ब्रेकडाउन — तुरंत रिपोर्ट करें'।")
                )
            )
        )
    )
)

@Composable
internal fun DevanagariTokensManual() = DevanagariManualView(
    DevTabManual(
        tabTitle = "टोकन्स (Tokens) — संपूर्ण गाइड",
        location = "Customize → Tokens (और Inputs टैब)",
        howItWorks = "टोकन एक बार बनाया गया 'स्मार्ट शॉर्टकट' {नाम} होता है। आप किसी शीट के 1 सेल, हर पंक्ति, सभी फीडरों, मैनुअल इनपुट या IF/ELSE IF शर्त से वैल्यू निकालकर {नाम} बना सकते हैं और फिर Text Tpl, Remarks, Excel, PDF या My Tabs में कहीं भी लगा सकते हैं।",
        connections = "हर टैब (Events, Feeders, Register, 33 kV, Meta, My Tabs) से डेटा लेता है → Text Tpl Header/Item/Footer, Excel सेल मैपिंग, Reg Cols, 33kV Cols, और दूसरे Tokens को देता है।",
        topics = listOf(
            DevTopicBlock(
                title = "1. Source (डेटा कहाँ से लाएँ)",
                badge = "7 डेटा सोर्स",
                options = listOf(
                    DevOptionDetail("33 kV Report / Register / Events / Feeders", "असली रिपोर्ट और शीट के कॉलम उठाने के लिए (जैसे usefulSupply, actualSupply, fdRemark, evRemark, count, duration)।", "1 फीडर का रिमार्क: Source=Feeders → Column=Feeder Remark।"),
                    DevOptionDetail("META (ग्लोबल जानकारी)", "date, mode, validCount, errorCount, historyCount, और 4 Universal Summary टोकन (allRemarks, kv132Remarks, kv33Remarks, otherKvRemarks)।", "Source=META → Column=132 kV Remarks।"),
                    DevOptionDetail("STATIC (फिक्स्ड टेक्स्ट / मिला हुआ टेक्स्ट)", "खुद का लिखा हुआ टेक्स्ट जिसमें दूसरे {token} भी मिला सकते हैं।", "'कुल व्यवधान: {all_ro}'।"),
                    DevOptionDetail("Custom Tab (My Tabs)", "आपके खुद के बनाए किसी टैब के किसी सेल या पूरे कॉलम से वैल्यू लाता है।", "Shift Staff टैब से आज के ऑपरेटर का नाम।")
                )
            ),
            DevTopicBlock(
                title = "2. 'Kiske liye' (Scope) और 'Kis feeder ka'",
                badge = "सबसे ज़्यादा उपयोगी सेटिंग",
                options = listOf(
                    DevOptionDetail("Sirf yahi feeder (SINGLE)", "नीचे 'Kis feeder ka' से सिर्फ 1 फीडर चुनें। यह टोकन Header/Footer/Excel में कहीं भी चलता है!", "CB-1 CIL की supply = {sup_1}, remark = {rem_1}।"),
                    DevOptionDetail("Har line ka apna feeder (ROW)", "आइटम लाइन या टेबल के अंदर हर पंक्ति अपने खुद के फीडर की वैल्यू पाती है।", "33 kV या Register के कस्टम कॉलम में ऑटो वैल्यू।"),
                    DevOptionDetail("Sabhi (ALL) — अब Line format और Feeder filter के साथ!", "सारे फीडरों की वैल्यू एक साथ: 'Alag line', 'Total', या 'Count'। अब 'Sirf chune hue feeders' चिप्स से सिर्फ मनचाहे फीडर चुन सकते हैं और 'Line format' बॉक्स में अपना फॉर्मेट लिख सकते हैं ({name}, {cbNo}, {kv}, {value}, {feederDisplay})!", "Line format='CB-{cbNo} {name} {value}' + सिर्फ CB-1, CB-2 चुनें → सिर्फ वही 2 लाइनें नए फॉर्मेट में!")
                )
            ),
            DevTopicBlock(
                title = "3. Pick, Format, Fallback और एडवांस बिल्डर्स",
                badge = "जब डेटा खाली या बहुत बड़ा हो",
                options = listOf(
                    DevOptionDetail("Pick (पहली वैल्यू / सभी कॉमा से / Count / Duration / Timings)", "एक फीडर में कई इवेंट हों तो क्या निकालना है।", "Count = 3, Timings = '0500 to 0520, 0800 to 0815'।"),
                    DevOptionDetail("Format (0230 / 2.30 / 150 minutes)", "अवधि को जिस रूप में दिखाना हो चुनें।", "HHMM = 0230, DOT = 2.30, MINUTES = 150।"),
                    DevOptionDetail("Fallback (Dash / Khali / Custom / Poori line hata do)", "जब आज वैल्यू खाली हो। 'Poori line hata do' (REMOVE_LINE) WhatsApp रिपोर्ट के लिए जादू जैसा है—पूरी खाली लाइन गायब!", "CB-3 में कोई घटना नहीं → {rem_3} वाली पूरी लाइन गायब!"),
                    DevOptionDetail("Manual Input (17 टाइप)", "Inputs टैब में रोज़ भरने का फ़ॉर्म बनता है (T/F load, Roasting, Bus Losses आदि)।", "40-MVA T/F-1 load → Number input + unit 'A'।"),
                    DevOptionDetail("Pick from Sheet + Join/Fallback Multi-source", "टेबल पर सीधे टैप करके सेल चुनें, या 2 सोर्स मिलाकर पहला नॉन-खाली उठाएँ।", "पहले Register से ढूँढो, न मिले तो Feeders से लो।")
                )
            ),
            DevTopicBlock(
                title = "4. Cross-Tab / Conditional / Comparison Rules (सभी 31 नियम — पूरी तस्वीर साफ़!)",
                badge = "← Swipe → 3 तरह के नियम",
                options = listOf(
                    DevOptionDetail("समूह A — एकल (Unary) नियम (न Value बॉक्स, न Source B)", "'Data hai (not empty)' और 'Data nahi hai (empty)'। ये सिर्फ Source A को देखते हैं कि वहाँ कुछ लिखा है या खाली है।", "IF 33kV > remarks 'Data hai' → 'Remark मौजूद' ELSE 'कोई रिमार्क नहीं'।"),
                    DevOptionDetail("समूह B — Source A बनाम Source B नियम (Value बॉक्स इसलिए नहीं दिखता!)", "Condition रो को दाईं ओर स्वाइप करें तो मिलते हैं: 'A me hai, B me NAHI', 'B me hai, A me NAHI', 'Dono me hai', 'Dono me NAHI', 'A = B', 'A != B', 'A > B', 'A >= B', 'A < B', 'A <= B', 'A contains B', 'B contains A'। इनमें Source B (दूसरी शीट/कॉलम/टोकन) खुद ही तुलना की वैल्यू है — इसलिए अलग Value बॉक्स नहीं खुलता!", "Source A: 33kV > actualSupply | Rule: 'A < B' | Source B: 33kV > scheduledSupply → कम सप्लाई पकड़ें!"),
                    DevOptionDetail("समूह C — Source A बनाम Fixed Value नियम (Value बॉक्स खुलता है!)", "Condition रो को और दाईं ओर स्वाइप करें तो मिलते हैं: '=', '!=', 'contains', 'not contains', 'starts with', 'ends with', 'regex', 'in list (comma)', 'not in list', 'between (min..max)', '>', '>=', '<', '<=', 'count >', 'count =', 'count <'। इनमें Source B छुप जाता है और नीचे fixed Value लिखने का बॉक्स खुलता है!", "Source A: Register > usefulSupply | Rule: '<' | Value: '2200' → 'LOW SUPPLY'।"),
                    DevOptionDetail("Source A और Source B में क्या चुनें?", "33 kV Report, Register, Events, Feeders, Meta, Token, या आपका कोई My Tab! CB (opt.) खाली छोड़ें तो ROW/सभी संदर्भ में ऑटो मैच होता है; specific CB लिखें (जैसे 9) तो सिर्फ CB-9 चेक होता है।", "Meta में allRemarks/kv132Remarks/kv33Remarks; Events में evRemark/duration; Feeders में fdRemark!"),
                    DevOptionDetail("'+ Add Shart' + AND / OR (दोनों नियम साथ कैसे मिलाएँ?)", "अगर आप चाहते हैं 'A me hai, B me NAHI' भी चेक हो AND किसी कॉलम की वैल्यू भी 'TR' से चेक हो → Source B के नीचे '+ Add Shart' दबाएँ! Shart 1 में Source B नियम और Shart 2 में fixed Value नियम लगाएँ। ऊपर AND (सभी सच हों) या OR (कोई 1 सच हो) चुनें।", "Shart 1: actualSupply < scheduledSupply AND Shart 2: reason contains 'TR' → 'Trip Loss'!"),
                    DevOptionDetail("'+ Add ELSE IF Branch' और THEN / ELSE आउटपुट", "कई स्तर के फैसले (जैसे 2400 = Full, 2000–2399 = Normal, वरना Critical) के लिए '+ Add ELSE IF Branch' जोड़ें। ऊपर से नीचे पहली सही ब्रांच चलती है। 'Text / {token}' से अपना टेक्स्ट/टोकन लिखें; 'Tab se live value' से सीधे किसी दूसरी शीट की लाइव वैल्यू लौटाएँ!", "IF usefulSupply = 2400 THEN 'Full' ELSE IF usefulSupply >= 2000 THEN 'OK' ELSE 'Alert'!")
                ),
                combos = listOf(
                    DevComboExample(
                        title = "उदाहरण 1: Cross-Tab तुलना (A me hai, B me NAHI)",
                        combination = "Source A = Feeders (cbNo) | Rule = 'A me hai, B me NAHI' | Source B = 33 kV Report (remarks) | THEN = 'Clear' | ELSE = 'Check Remark'",
                        output = "Feeders में है पर 33 kV Remarks में नहीं → 'Clear', वरना 'Check Remark'।"
                    ),
                    DevComboExample(
                        title = "उदाहरण 2: 2 शीट + Fixed Value एक साथ (AND)",
                        combination = "Shart 1: Register.usefulSupply < 2300  AND  Shart 2: Events.type = BD  THEN = 'Major BD Loss'  ELSE = 'Normal'",
                        output = "सिर्फ जब सप्लाई 2300 से कम हो और BD इवेंट भी हो, तभी 'Major BD Loss'!"
                    )
                ),
                tip = "जब भी 'A me hai, B me NAHI' जैसा नियम चुनें तो Source B का 'Col B / Token' बॉक्स खाली न छोड़ें — नीचे चिप्स से एक कॉलम ज़रूर चुनें!"
            )
        )
    )
)

@Composable
internal fun DevanagariLayoutMyTabsBackupManual() = DevanagariManualView(
    DevTabManual(
        tabTitle = "Headers, Layout, My Tabs और History & Backup — संपूर्ण गाइड",
        location = "Customize → Headers / Layout / My Tabs / History & Backup",
        howItWorks = "ये चारों टैब आपके ऐप का डिज़ाइन, अपने नए कस्टम टैब और पूरा डेटा सुरक्षित रखने का काम सँभालते हैं।",
        connections = "Headers (Reg/33kV नाम और क्रम) → Layout (प्रिंट व PDF) → My Tabs (Events/Feeders/Text Tpl/Tokens से जुड़े नए टैब) → History & Backup (सब कुछ 1 JSON में सुरक्षित)।",
        topics = listOf(
            DevTopicBlock(
                title = "1. Headers और Layout टैब",
                badge = "दिखावट, क्रम और PDF स्टाइल",
                options = listOf(
                    DevOptionDetail("Headers (Rename / Show-Hide / Reorder)", "33 kV और Register के कॉलम का नाम, दिखाना/छुपाना और आगे-पीछे क्रम बदलें। Reg Cols व 33kV Cols से सिंक रहता है।", "जिन कॉलम की ज़रूरत नहीं उन्हें छुपा दें।"),
                    DevOptionDetail("Layout (Width / Row Height / Font / Wrap Text)", "टेबल को आरामदायक और पढ़ने लायक बनाएँ। Wrap Text ON करने पर लंबा रिमार्क 2-3 लाइन में साफ दिखता है।", "Remarks में Wrap Text ON + Font 9.5sp।"),
                    DevOptionDetail("PDF Orientation, Heading, Notes & Totals Row", "Portrait/Landscape और हेडिंग/नोट/टोटल पंक्ति ON/OFF करें।", "Register के लिए Landscape बेस्ट है।"),
                    DevOptionDetail("PDF Summary Item Block (नया! Register और 33 kV PDF)", "Register या 33 kV चुनने पर नीचे Summary Heading, Source (Events / Feeders / 33 kV / Register) और Item Template भरें। PDF के अंत में साफ SUMMARY NOTES पेज अपने आप जुड़ जाता है!", "Source=Events, Item='• CB-{cbNo} {se}-{tak} {type} {evRemark}' → सारी ट्रिप बुलेट लिस्ट PDF के अंत में!")
                )
            ),
            DevTopicBlock(
                title = "2. My Tabs (अपने खुद के नए टैब बनाएँ)",
                badge = "डायनामिक शीट बिल्डर + WhatsApp Text Export",
                options = listOf(
                    DevOptionDetail("नया टैब + Icon + Columns", "अपनी लॉगबुक के लिए अलग शीट बनाएँ (जैसे 'Shift Duty', 'Battery Log', 'Transformer Load')।", "कॉलम जोड़ें: Shift, Operator, Voltage, Remark।"),
                    DevOptionDetail("WhatsApp Text Export (Item Template) + 'Text' बटन!", "Custom Tab सेटिंग्स में Export Header, Item Template और Separator सेट करें। अब उस टैब में ऊपर 'Text' बटन दबाते ही सारी पंक्तियाँ WhatsApp-ready लिस्ट बनकर दिखेंगी और 1 टैप में कॉपी हो जाएँगी!", "Header='*Shift Log*', Item='{rowIndex}. {operator} - {voltage}' → 1 टैप में कॉपी!") ,
                    DevOptionDetail("Fill Column / Open Tab / Text Tpl व Token लिंक", "Custom Tab के हर कॉलम को सीधे Text Tpl सोर्स और Tokens में उपयोग कर सकते हैं।", "Shift टैब से {operator_name} सीधे WhatsApp Header में!")
                )
            ),
            DevTopicBlock(
                title = "3. History & Backup (डेटा सुरक्षा और शेयर)",
                badge = "100% ऑफलाइन JSON बैकअप",
                options = listOf(
                    DevOptionDetail("Save Day / History Restore / Delete", "हर दिन का रिकॉर्ड तारीख के साथ सेव रखें और पुरानी किसी भी तारीख को कभी भी वापस खोलें।", "17/12/2026 की रिपोर्ट वापस देखकर PDF दोबारा बनाएँ।"),
                    DevOptionDetail("Export JSON / Share / Import JSON (Preview के साथ)", "पूरा डेटा + आपकी सारी कस्टमाइज़ेशन (Tokens, Rules, Remarks, Universal Remarks, Text Tpls, Highlights, My Tabs, Layout) 1 फ़ाइल में सेव/शेयर करें।", "नए फ़ोन में JSON इंपोर्ट करते ही पूरा ऐप पहले जैसा तैयार!")
                ),
                tip = "इंपोर्ट करने से पहले स्क्रीन पर Preview दिखता है—सिर्फ Apply दबाने पर ही डेटा बदलता है।"
            )
        )
    )
)
