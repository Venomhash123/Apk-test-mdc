package com.example.ui.guide

import androidx.compose.runtime.Composable

@Composable
internal fun DevanagariEventsManual() = DevanagariManualView(
    DevTabManual(
        tabTitle = "इवेंट्स टैब (Events) — संपूर्ण गाइड",
        location = "नीचे बार → Events",
        howItWorks = "यह पूरे ऐप का मुख्य डेटा इनपुट टैब है। दिन भर के सभी ट्रिपिंग (TR), ब्रेकडाउन (BD), ट्रिप+ब्रेकडाउन (TRBD), शटडाउन (SD), रोस्टिंग (RO/OP/FR) और जैक बस फीड (JB) यहाँ दर्ज होते हैं। जैसे ही आप कोई सेल भरते हैं, वैलिडेशन इंजन तुरंत जाँचता है कि एंट्री सही है (हरा OK) या गलत (लाल एरर)।",
        connections = "Feeders टैब से CB नंबर और kV मिलाता है → Register और 33 kV Report का पूरा हिसाब बनाता है → Remarks और Universal Remarks बनाता है → Highlights और Text Tpl/Excel/PDF को डेटा देता है।",
        topics = listOf(
            DevTopicBlock(
                title = "1. ऊपर का बार (Top Bar) — मोड, तारीख, ज़ूम और बटन",
                badge = "हर टैब पर काम करता है",
                summary = "टॉप बार पूरे ऐप का कंट्रोल सेंटर है।",
                options = listOf(
                    DevOptionDetail("E / R मोड बटन", "E (Entry मोड) में तेज़ी से डेटा भरने के लिए रिपोर्ट कैलकुलेशन रुका रहता है। R (Report मोड) में रजिस्टर, 33 kV रिपोर्ट, रिमार्क और सभी रिपोर्ट टोकन लाइव तैयार होते हैं।", "डेटा भरते समय E चुनें; रिपोर्ट/PDF/Excel/Text देखने से पहले R चुनें।"),
                    DevOptionDetail("तारीख (Date Picker)", "जिस दिन की सप्लाई रिपोर्ट बना रहे हैं, वह तारीख यहाँ से चुनें। यही तारीख {date} टोकन, PDF हेडर, Excel नाम और History सेव में जाती है।", "17/12/2026 चुनने पर {date} = 17/12/2026।"),
                    DevOptionDetail("ज़ूम (App / Sheet)", "App ज़ूम पूरे ऐप के अक्षर बड़ा-छोटा करता है। Sheet ज़ूम हर टैब के लिए अलग-अलग टेबल साइज सेव करता है।", "Events में 100% और Register में 80% रख सकते हैं।"),
                    DevOptionDetail("Customize बटन", "Health, Dropdowns, Rules, Remarks, Text Tpl, Headers, Reg Cols, 33kV Cols, Extra Cols, Highlights, Layout, Tokens, My Tabs और History & Backup यहीं खुलते हैं।", "किसी भी नियम या रंग को बदलने के लिए दबाएँ।")
                )
            ),
            DevTopicBlock(
                title = "2. Events के हर कॉलम का मतलब और काम",
                badge = "8 मुख्य कॉलम + Check + Extra Cols",
                summary = "हर पंक्ति (Row) एक बिजली घटना को दर्शाती है।",
                options = listOf(
                    DevOptionDetail("CB No.", "फीडर का सर्किट ब्रेकर नंबर (Feeders टैब से मैच होना चाहिए)।", "CB = 1 (CIL फीडर) या 72 (132 kV PTPJV)।"),
                    DevOptionDetail("Se (शुरू का समय)", "4 अंकों में घटना शुरू होने का समय (24 घंटे फॉर्मेट में, 0000 से 2359)।", "सुबह 5:05 बजे = 0505।"),
                    DevOptionDetail("Flag (रिले फ्लैग)", "Dropdowns टैब से बना कोड (जैसे OC, EF, AR)। गलत कोड लिखने पर Warning/Error आ सकता है।", "oc = Over Current → {flagFull} में पूरा नाम।"),
                    DevOptionDetail("Tak (खत्म होने का समय)", "4 अंकों में खत्म होने का समय (0001 से 2400)। सामान्यतः Tak हमेशा Se से बड़ा होना चाहिए।", "Se=0505, Tak=0510 → अवधि 0005 (5 मिनट)।"),
                    DevOptionDetail("Type (घटना का प्रकार)", "TR (ट्रिपिंग), BD (ब्रेक डाउन), TRBD (दोनों साथ), SD (शट डाउन), RO (रोस्टिंग), OP (ओपन), FR (फ्री), JB (जैक बस फीड)।", "Type = TR → Register के ट्रिपिंग कॉलम में जाएगा।"),
                    DevOptionDetail("कारण (Reason — Events col F / side)", "पहले इसका नाम Side था। यहाँ D (Distribution end), T (Transmission end) या कोई भी कारण कोड/टेक्स्ट भरें। यह डिफ़ॉल्ट रूप से Register के BD/SD/RO 'कारण' कॉलम में जाता है और रिमार्क में {sideEnd} बनने के काम भी आता है।", "कारण = D → Register कारण = 'D' और रिमार्क: 0705 to 1020 s/d 'd' end।"),
                    DevOptionDetail("Remark (Events col G — evReason)", "कारण (Reason) कॉलम के ठीक बाद Remark कॉलम। किसी भी घटना के बारे में अतिरिक्त जानकारी यहाँ लिखें (जैसे 'इंसुलेटर पंचर', 'लाइन परमिट', 'ग्रिड फेल')। Remarks टैब में इसे {remarkReason} प्लेसहोल्डर से कहीं भी जोड़ सकते हैं, और Customize → Rules → Register Calc में BD/SD/RO 'कारण' के अंदर स्विच ON करके इसे 'कारण' के साथ जोड़ (attach) भी सकते हैं।", "Remark = 'जंपर टूटा' → {remarkReason} में दिखेगा, और Attach ON करने पर Register कारण में 'D - जंपर टूटा' बनेगा।"),
                    DevOptionDetail("Jack Bus CB", "जब Type = JB हो, तब यहाँ उस जैक बस फीडर का CB नंबर डालें जिससे सप्लाई चालू थी।", "CB-1 में Type=JB, Jack Bus CB=8 → सप्लाई CB-8 से फीड मानी जाएगी।"),
                    DevOptionDetail("Check कॉलम", "ऑटोमेटिक जाँच का नतीजा (OK या ग़लती का कारण)। ओवरलैप, गलत समय, अनजान CB, और Rules की क्रॉस-कॉलम शर्तें (requiredWithColumns) तुरंत दिखती हैं।", "Se=1200, Tak=1100 → लाल एरर: Tak, Se से छोटा है।")
                )
            ),
            DevTopicBlock(
                title = "3. कॉम्बिनेशन उदाहरण (Events कैसे जोड़कर काम करता है)",
                badge = "रियल सबस्टेशन केस",
                summary = "अलग-अलग Type और Jack Bus भरने से Register और 33 kV Report का आउटपुट कैसे बदलता है:",
                combos = listOf(
                    DevComboExample(
                        title = "TR + BD को पास-पास समय में भरना",
                        combination = "Row1: CB=9, 0420–0425, TR | Row2: CB=9, 0430–0705, TRBD, Side=D",
                        output = "Register में Row1 ट्रिपिंग (0005) और Row2 ट्रिप/BD में दिखेंगे। Universal Remarks (Merge ON + Window 5m) दोनों के बीच 5m गैप होने से अपने नियम अनुसार मर्ज या अलग दिखाएगा।"
                    ),
                    DevComboExample(
                        title = "Jack Bus (JB) से फीडर चलाना",
                        combination = "Feeders में CB-8 पर Jack Bus = Y। Events में CB-1 पर 1000–1200 Type=JB, Jack Bus CB=8।",
                        output = "अगर इसी 1000–1200 के बीच CB-1 की कोई ट्रिप हुई तो उसकी गणना CB-8 के हिसाब से एडजस्ट होगी और 33 kV Remarks में '(fed by CB-8)' नोट जुड़ सकता है।"
                    ),
                    DevComboExample(
                        title = "RO / OP / FR (रोस्टिंग)",
                        combination = "CB=1, 1400–1500, Type=RO",
                        output = "Register में 'कुल व्यवधान RO सहित' = 0100, 'RO छोड़कर' = 0000। 33 kV Report में सप्लाई 23.00 (DOT) या 2300 (HHMM) दिखेगी।"
                    ),
                    DevComboExample(
                        title = "Events में Extra Column + Highlight",
                        combination = "Extra Col 'Load' (Number) + Highlight नियम: Type=TR AND Dur > 0030 → लाल रंग + Count as Error",
                        output = "30 मिनट से लंबी ट्रिप वाली पूरी पंक्ति लाल दिखेगी और Error Count में 1 जुड़ जाएगा।"
                    )
                ),
                tip = "यदि आप Events में 'New Row' दबाकर खाली पंक्ति छोड़ दें तो वह रिपोर्ट में नहीं गिनी जाती। गलती होने पर Top Bar में Clear/Undo से ठीक कर सकते हैं।"
            )
        )
    )
)

@Composable
internal fun DevanagariFeedersManual() = DevanagariManualView(
    DevTabManual(
        tabTitle = "फीडर्स टैब (Feeders) — संपूर्ण गाइड",
        location = "नीचे बार → Feeders",
        howItWorks = "यहाँ सबस्टेशन के सभी फीडर और ट्रांसफार्मर की मास्टर सूची रखी जाती है। यही सूची तय करती है कि कौन सा फीडर 33 kV रिपोर्ट में दिखेगा, किस पर जैक बस नियम लागू होगा, और किसका kV कितना है (132 / 33 / 11 / 220)।",
        connections = "Events की CB वैलिडेशन → Register के ब्लॉक और नाम → 33 kV Report की पंक्तियाँ (सिर्फ Y वाले) → Universal Remarks के kV ग्रुप (132/33/Other) → Single Custom Token की ड्रॉपडाउन लिस्ट।",
        topics = listOf(
            DevTopicBlock(
                title = "1. Feeders के हर कॉलम और स्विच का असर",
                badge = "5 मुख्य कॉलम + Extra Cols",
                summary = "हर एक कॉलम सीधे रिपोर्ट और टोकन को प्रभावित करता है।",
                options = listOf(
                    DevOptionDetail("CB No.", "ब्रेकर का यूनिक नंबर। पूरे ऐप में Events, Register और Custom Token इसी CB नंबर से फीडर ढूँढते हैं।", "CB=1, 2, ..., 10, 72, 74 (या TF1 जैसे कोड भी चल सकते हैं)।"),
                    DevOptionDetail("kV (वोल्टेज लेवल)", "फीडर का वोल्टेज। Universal Remarks के {kv132Remarks}, {kv33Remarks}, {otherKvRemarks} इसी कॉलम से अलग होते हैं।", "132 डालने पर {kv132Remarks} में आएगा; 33 पर {kv33Remarks} में; 11/220 पर {otherKvRemarks} में।"),
                    DevOptionDetail("Name (फीडर नाम)", "फीडर का छोटा या पूरा नाम जो Register हेडिंग, 33 kV रिपोर्ट और {feeder} / {fdRemark} में दिखता है।", "CIL, LP, Civil Line, PTPJV, 40-MVA T/F I।"),
                    DevOptionDetail("Show in 33 kV (Y / N)", "Y होने पर ही यह फीडर 33 kV Report टेबल में दिखेगा। N होने पर 33 kV रिपोर्ट से छुपा रहेगा, लेकिन Register और Universal Remarks में चालू रहेगा!", "132 kV CB-72 और T/F-I पर N रखें ताकि 33 kV टेबल साफ रहे, पर Register में उनकी सप्लाई निकले।"),
                    DevOptionDetail("Jack Bus (Y / N)", "Y चुनने पर यह फीडर जैक बस (JB) के रूप में काम करता है। इसकी उपयोगी आपूर्ति (Useful Supply) = '24:00 − outage' की जगह 'JB Feed समय − outage' से निकलती है।", "CB-8 JB पर Y रखने से जब कोई फीडर इससे फीड न हो, तो सप्लाई NIL दिखेगी।")
                )
            ),
            DevTopicBlock(
                title = "2. कॉम्बिनेशन उदाहरण (Feeders सेटिंग्स के नतीजे)",
                badge = "कैसे मेल बनाकर उपयोग करें",
                combos = listOf(
                    DevComboExample(
                        title = "132 kV फीडर को 33 kV रिपोर्ट से छुपाना, पर Text Tpl में लेना",
                        combination = "CB=72, kV=132, Name=PTPJV, 33kV=N, Jack Bus=N",
                        output = "33 kV Report टेबल में CB-72 नहीं दिखेगा, लेकिन Register में इसकी supply (2330) और {kv132Remarks} / Single Token {rem_72} में इसका रिमार्क पूरा मिलेगा!"
                    ),
                    DevComboExample(
                        title = "Feeders में Extra Column (Max Load) जोड़ना",
                        combination = "Extra Cols → Sheet=Feeders → Name='Max Load' (Text)",
                        output = "हर फीडर के सामने ही उसका लोड भर सकते हैं (जैसे '157 A' या 'Only line charge') और Text Tpl / Token में उपयोग कर सकते हैं।"
                    ),
                    DevComboExample(
                        title = "ट्रांसफार्मर (T/F) ब्लॉक बनाना",
                        combination = "CB=TF1, kV=132, Name=40-MVA T/F I, 33kV=N, Jack Bus=N",
                        output = "Register से {sup_tf1} लेकर Text Tpl में '40-MVA T/F I- 2400' दिखा सकते हैं।"
                    )
                ),
                tip = "यदि किसी फीडर को डिलीट करते हैं और उसका डेटा Events में मौजूद है, तो Events में 'अज्ञात CB' एरर दिखेगा और Single Tokens में Health चेक चेतावनी देगा।"
            )
        )
    )
)

@Composable
internal fun DevanagariReportsManual() = DevanagariManualView(
    DevTabManual(
        tabTitle = "रिपोर्ट्स टैब (Reports: Register, 33 kV, Text, PDF, Excel)",
        location = "नीचे बार → Reports (सिर्फ R मोड में पूरा डेटा बनता है)",
        howItWorks = "यह आउटपुट और एक्सपोर्ट टैब है। यहाँ Events और Feeders के सही डेटा से दो लाइव टेबल (Register और 33 kV Report) और तीन एक्सपोर्ट (WhatsApp Text Report, PDF, और Excel .xlsx फ़ाइल भरना) तैयार होते हैं।",
        connections = "Reg Cols और 33kV Cols के नियम (Format / Override / IF-ELSE IF) लाइव लगते हैं → Layout से चौड़ाई/फ़ॉन्ट/PDF स्टाइल → Text Tpl से WhatsApp टेक्स्ट → Tokens से Excel के एक्स्ट्रा सेल।",
        topics = listOf(
            DevTopicBlock(
                title = "1. Register सब-टैब (रजिस्टर शीट)",
                badge = "8 बिल्ट-इन कॉलम + Custom Reg Cols",
                summary = "हर फीडर के लिए एक अलग ब्लॉक बनता है जिसमें उस फीडर की सारी घटनाएँ समय के क्रम में दिखती हैं।",
                options = listOf(
                    DevOptionDetail("CB", "फीडर का CB नंबर (जैसे CB-1)। डिफ़ॉल्ट फॉर्मेट RAW रहता है ताकि CB कभी टाइम न बने।", "पहली रो में CB-1, दूसरी रो खाली।"),
                    DevOptionDetail("ट्रिपिंग (Se / Tak / Dur / फ्लैग)", "TR और TRBD घटनाएँ यहाँ दिखती हैं। अवधि के ठीक बाद नया 'फ्लैग' (tripFlag) कॉलम है जिसमें डिफ़ॉल्ट रूप से Events का Flag जाता है। TRBD होने पर Tak और Dur में '-' दिखता है।", "0105 से 0110, 0005, oc (DOT में 0.05, MINUTES में 5)।"),
                    DevOptionDetail("ब्रेक डाउन (Se / Tak / Dur / कारण)", "BD और TRBD घटनाओं का समय, अवधि और 'कारण' (bdReason) कॉलम — डिफ़ॉल्ट रूप से इसमें Events Col F 'कारण (Reason)' आता है। Rules → Register Calc में 'Attach Remark' ON करके Events Col G Remark भी इसके साथ जोड़ सकते हैं।", "0430 से 0705, 0235, D (या D - जंपर टूटा)।"),
                    DevOptionDetail("शट डाउन (Se / Tak / Dur / कारण)", "SD घटनाएँ और उनका 'कारण' (sdReason) — डिफ़ॉल्ट रूप से Events Col F 'कारण (Reason)' आता है (+ वैकल्पिक Remark attach)।", "0705 से 1020, 0315, D (या D - लाइन परमिट)।"),
                    DevOptionDetail("रोस्टिंग / OP / FR (Se / Tak / Dur / प्रकार / कारण)", "RO, OP और FR घटनाएँ, उनका प्रकार और 'कारण' (roReason) — डिफ़ॉल्ट रूप से Events Col F 'कारण (Reason)' आता है (+ वैकल्पिक Remark attach)।", "1400 से 1500, 0100, RO, D।"),
                    DevOptionDetail("कुल व्यवधान (RO सहित / RO छोड़कर)", "सभी ओवरलैप मर्ज करके निकला असली कुल व्यवधान। Rules → Register Calc से इसका फ़ॉर्मूला खुद बदल सकते हैं।", "यदि TR=1000–1030 और BD=1015–1045, तो ओवरलैप हटकर कुल 0045 बनेगा।"),
                    DevOptionDetail("उपयोगी आपूर्ति (Useful Supply)", "सामान्य फीडर = 24:00 − कुल व्यवधान। Jack Bus = JB फीड समय − कुल व्यवधान। 0 होने पर NIL। Rules → Register Calc और Engine & Range से पूरा कंट्रोल आपके हाथ में है।", "2355 (HHMM) या 23.55 (DOT) या 1435 (MINUTES)।")
                )
            ),
            DevTopicBlock(
                title = "2. 33 kV Report सब-टैब",
                badge = "7 मुख्य कॉलम + Extra Cols",
                summary = "केवल उन्हीं फीडरों की लाइनें दिखाता है जिनमें Feeders टैब में 'Show in 33 kV = Y' चुना है।",
                options = listOf(
                    DevOptionDetail("Substation / Feeder Name", "पहली पंक्ति में Substation और हर पंक्ति में 'नाम, (CB-नंबर)' दिखता है।", "CIL, (CB-1)।"),
                    DevOptionDetail("Scheduled Supply", "निर्धारित सप्लाई (डिफ़ॉल्ट 24)।", "24।"),
                    DevOptionDetail("Actual Supply", "24:00 − (TR/BD/SD/RO मर्ज + Jack Bus एडजस्टमेंट)। Format से HHMM (2355) या DOT (23.55) या MINUTES कर सकते हैं।", "5 मिनट ट्रिप पर DOT = 23.55, HHMM = 2355।"),
                    DevOptionDetail("Compensated / Reason / Remarks", "Reason अपने-आप साइड/दोष से बनता है। Remarks सीधे Remarks टेंपलेट और कस्टम रूल्स से बनता है।", "0105 to 0110 trip, 0705 to 1020 s/d 'd' end।")
                )
            ),
            DevTopicBlock(
                title = "3. एक्सपोर्ट बटन — Text Report, PDF और Excel (.xlsx)",
                badge = "WhatsApp, प्रिंट और ऑफिस फाइल",
                options = listOf(
                    DevOptionDetail("Text Report (Copy / Share)", "Customize → Text Tpl के एक्टिव टेम्पलेट से पूरा मैसेज बनाकर तुरंत कॉपी या WhatsApp शेयर करें।", "बोल्ड *Good morning sir* और सभी कस्टम टोकन सहित रिपोर्ट।"),
                    DevOptionDetail("PDF Export", "Register या 33 kV Report को सुंदर प्रिंट-रेडी PDF बनाता है। Layout टैब से Orientation (Portrait/Landscape), Font और Margins कंट्रोल होते हैं।", "Landscape A4 में सभी कॉलम एक पेज में साफ आते हैं।"),
                    DevOptionDetail("Excel Fill (.xlsx)", "अपनी ऑफिस की असली Excel टेम्पलेट फ़ाइल चुनें, कॉलम मैप करें और एक्स्ट्रा सेल (जैसे D7 → {sup_tf1}) जोड़ें। पुराने फ़ॉर्मूले खराब हुए बिना ताज़ा वैल्यू भर जाती है!", "हर रोज़ नई Excel कॉपी तारीख के नाम के साथ बनती है।")
                ),
                tip = "यदि Excel या PDF में कोई टोकन टूटा हो तो एक्सपोर्ट से पहले चेतावनी (Warning) बॉक्स खुलता है ताकि गलत रिपोर्ट गलती से शेयर न हो।"
            )
        )
    )
)

@Composable
internal fun DevanagariInputsManual() = DevanagariManualView(
    DevTabManual(
        tabTitle = "इनपुट्स टैब (Inputs) — संपूर्ण गाइड",
        location = "नीचे बार → Inputs",
        howItWorks = "जब आप Customize → Tokens में कोई 'Manual Input' टोकन बनाते हैं, तो उसकी रोज़ की वैल्यू भरने का फॉर्म यहाँ अपने-आप दिखता है।",
        connections = "हर इनपुट की वैल्यू {token_name} बनकर Text Tpl (Header/Item/Footer), Excel सेल मैपिंग, Highlights, Remarks और दूसरे Conditional Tokens में तुरंत लाइव जाती है।",
        topics = listOf(
            DevTopicBlock(
                title = "1. Inputs कैसे भरें और वैलिडेशन कैसे काम करता है",
                badge = "17 तरह के डेटा टाइप",
                summary = "टोकन बनाते समय चुना गया टाइप यहाँ कीबोर्ड और जाँच तय करता है।",
                options = listOf(
                    DevOptionDetail("Any Text / Multi-line Text", "कोई भी अक्षर, लोड नोट, या लंबा संदेश।", "'Only line charge from other end' या 'Weather clear'।"),
                    DevOptionDetail("Integer / Decimal / Percentage", "सिर्फ संख्याएँ या %। Min / Max सेट करने पर गलत संख्या पर लाल चेतावनी।", "157 (Integer), 0.44 (Decimal), 98.5% (Percentage)।"),
                    DevOptionDetail("Time (HHMM / HH:MM) & Duration", "सिर्फ सही समय या अवधि स्वीकार करता है।", "1430 या 14:30 या 0230।"),
                    DevOptionDetail("Date (DD/MM/YYYY या MM/DD/YYYY)", "सही तारीख फॉर्मेट चेक करता है।", "17/12/2026।"),
                    DevOptionDetail("Yes/No & Dropdown List", "टाइप करने की जगह सीधे चिप/लिस्ट से चुनने देता है।", "NIL / NORMAL / ALERT।"),
                    DevOptionDetail("Letters Only / Alphanumeric / Phone / Email / Custom Regex", "सिर्फ आपके चुने पैटर्न के अनुसार एंट्री लेने के लिए।", "Phone = +9198..., Regex = ^[A-Z]{2}\\d{2}$।"),
                    DevOptionDetail("Required + Default + Unit + Hint", "Required खाली छूटने पर Health चेक में वार्निंग। Unit बगल में दिखती है और Hint नीचे मार्गदर्शन देता है।", "Unit = 'A', Default = '0', Hint = 'पीक लोड भरें'।")
                )
            ),
            DevTopicBlock(
                title = "2. कॉम्बिनेशन उदाहरण (Inputs से पूरी रिपोर्ट में डेटा)",
                combos = listOf(
                    DevComboExample(
                        title = "ट्रांसफार्मर Max Load और Bus Losses",
                        combination = "Tokens में बनाएं: load_tf3 (Any Text, Unit='A'), loss_132 (Any Text) → Inputs में भरें '157 A' और '+0.44%'",
                        output = "Text Tpl में 'MAX Load - {load_tf3}' और '132KV BUS losses {loss_132}' लिखते ही ताज़ा मान छप जाएगा।"
                    ),
                    DevComboExample(
                        title = "Excel में Manual Input सीधे भेजना",
                        combination = "Inputs में loss_132 = +0.44% → Excel Fill में सेल E14 = {loss_132}",
                        output = "हर बार Excel भरने पर E14 में अपने-आप +0.44% भर जाएगा।"
                    )
                )
            )
        )
    )
)
