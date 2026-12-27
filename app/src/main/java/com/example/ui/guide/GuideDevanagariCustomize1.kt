package com.example.ui.guide

import androidx.compose.runtime.Composable

@Composable
internal fun DevanagariRemarksManual() = DevanagariManualView(
    DevTabManual(
        tabTitle = "रिमार्क्स टैब (Remarks) — संपूर्ण गाइड",
        location = "Customize → Remarks",
        howItWorks = "रिमार्क का पक्का फ़ॉर्मूला: Events (CB, Se, Tak, Flag, Type, Side, JB) + Feeders (Name, kV) + Rules/Templates = Remarks। यहाँ आप तय करते हैं कि हर घटना (TR, BD, TRBD, SD, RO, OP, FR) किस भाषा/वाक्य में दिखेगी।",
        connections = "33 kV Report का Remarks कॉलम → Universal Remarks → Text Tpl ({remarks}, {fdRemark}, {evRemark}, {allRemarks}, {kv132Remarks}, {kv33Remarks}, {otherKvRemarks}) → PDF और Excel Remarks सेल।",
        topics = listOf(
            DevTopicBlock(
                title = "1. इंटरैक्टिव रिमार्क प्रीव्यू (ऊपर का कार्ड)",
                badge = "लाइव टेस्टिंग",
                summary = "सेटिंग बदलने से पहले यहीं चेक करें कि रिमार्क कैसा दिखेगा।",
                options = listOf(
                    DevOptionDetail("वोल्टेज चिप्स (33 / 132 / 11 / 220 kV)", "जिस kV पर टैप करेंगे, प्रीव्यू उसी kV के कस्टम रूल्स जाँचेगा।", "132 kV टैप करने पर सिर्फ 132 kV वाले रूल्स का असर दिखेगा।"),
                    DevOptionDetail("Type चिप्स (TR / BD / TRBD / SD / RO / OP / FR)", "अलग-अलग घटना चुनकर देखें कि उसका टेंपलेट कैसा वाक्य बना रहा है।", "SD चुनते ही '0705 to 1020 s/d 'd' end' दिखेगा।"),
                    DevOptionDetail("Flag / Side / Min / CB बॉक्स", "अपना सैंपल डेटा बदलकर अवधि (Min), साइड (D/T), फ्लैग (oc/ef) और CB नंबर के साथ शर्तें जाँचें।", "Min = 45 डालने पर maxMinutes=30 वाला रूल बंद हो जाएगा।")
                )
            ),
            DevTopicBlock(
                title = "2. प्लेसहोल्डर्स (Placeholders) — टैप करके वाक्य में जोड़ें",
                badge = "13 बिल्ट-इन + आपके कस्टम प्लेसहोल्डर्स",
                options = listOf(
                    DevOptionDetail("{range} / {remarkSe} / {remarkTak} / {remarkDur}", "समय सीमा (0500 to 0530), शुरू समय (0500), खत्म समय (0530), और अवधि (0030)।", "'{range} trip' → '0500 to 0530 trip'।"),
                    DevOptionDetail("{remarkFlag} व {flagFull}", "छोटा कोड (oc) या Dropdowns में भरा पूरा नाम (Over Current)।", "'{flagFull}' → 'Over Current'।"),
                    DevOptionDetail("{remarkSide} व {sideEnd}", "अक्षर (D/T) या पूरा एंड टेक्स्ट ('d' end / 't' end)।", "'{range} s/d {sideEnd}' → '0705 to 1020 s/d 'd' end'।"),
                    DevOptionDetail("{remarkType} व {typeFull}", "प्रकार का कोड (TR) या पूरा नाम (Tripping)।", "'{typeFull}' → 'Tripping'।"),
                    DevOptionDetail("{cb}, {feeder}, {remarkKv}", "CB नंबर, फीडर का नाम और उसका वोल्टेज।", "'CB-{cb} {feeder} ({remarkKv}kV)' → 'CB-1 CIL (33kV)'।"),
                    DevOptionDetail("कस्टम प्लेसहोल्डर्स + Hide (×) / Sab dikhayein", "जो प्लेसहोल्डर काम के नहीं उन्हें × से छुपा सकते हैं और बाद में वापस ला सकते हैं।", "'Note' बनाकर वैल्यू 'Check relay' दें, फिर {Note} लिखें।")
                )
            ),
            DevTopicBlock(
                title = "3. बिल्ट-इन टेंपलेट्स, Separator और Custom Rules",
                badge = "पहले मैच वाला नियम जीतता है",
                options = listOf(
                    DevOptionDetail("TR / BD / TRBD / SD / RO / OP / FR / TR+BD Merged", "हर घटना का डिफ़ॉल्ट वाक्य। 'TR+BD Merged' तब चलता है जब TR और BD को एक साथ मर्ज किया जाए।", "TR = '{range} trip' → '0105 to 0110 trip'।"),
                    DevOptionDetail("Separator (जोड़ने वाला चिह्न)", "एक ही फीडर में कई घटनाएँ हों तो उनके बीच क्या आए (कॉमा, नई लाइन आदि)।", "', ' या '\\n' (नई लाइन के लिए)।"),
                    DevOptionDetail("Custom Rules (शर्त वाले रिमार्क)", "किसी खास kV, Type, Flag, Side, CB या अवधि (Min/Max Minutes) पर अलग वाक्य देने के लिए।", "अगर kV=132 और अवधि >= 30 मिनट → 'LONG GRID {range} {flagFull}'।"),
                    DevOptionDetail("Merge Mode (DEFAULT / MERGE / SEPARATE)", "किसी खास नियम में TR+BD मर्ज को ज़बरदस्ती ON या OFF करने के लिए।", "SEPARATE रखने पर TR अलग और BD अलग दिखेगा।")
                )
            )
        )
    )
)

@Composable
internal fun DevanagariUniversalRemarksManual() = DevanagariManualView(
    DevTabManual(
        tabTitle = "यूनिवर्सल रिमार्क्स (Universal Remarks) — संपूर्ण गाइड",
        location = "Customize → Remarks → Universal Remarks कार्ड",
        howItWorks = "यह 132 kV, 33 kV, 11 kV, 220 kV या किसी भी वोल्टेज के सभी फीडरों के रिमार्क एक ही जगह बनाकर 6 तैयार टोकन देता है, जिन्हें आप Text Tpl, Tokens और Excel में इस्तेमाल कर सकते हैं।",
        connections = "Feeders के kV और Name + Events के डेटा + Remarks नियमों से बनता है → 4 Summary टोकन (Header/Footer/Item/Excel/Meta Token) और 2 Row-only टोकन (सिर्फ Item line / Token)।",
        topics = listOf(
            DevTopicBlock(
                title = "1. मास्टर स्विच, Active kV Levels और Extra Custom kV",
                badge = "कौन-कौन से फीडर शामिल हों",
                options = listOf(
                    DevOptionDetail("Master Switch (ON / OFF)", "OFF करने पर सभी यूनिवर्सल रिमार्क टोकन खाली हो जाते हैं।", "हमेशा ON रखें अगर Text Tpl में रिमार्क टोकन लगा है।"),
                    DevOptionDetail("ALL kV चिप", "सबस्टेशन के हर वोल्टेज के फीडर शामिल होते हैं।", "33, 132, 11, 220 सब शामिल।"),
                    DevOptionDetail("132 kV / 33 kV / 11 kV / 220 kV चिप्स", "एक या कई चुनकर कॉम्बिनेशन बना सकते हैं।", "132 और 33 चुनने पर 11 kV के फीडर रिमार्क से बाहर हो जाएँगे।"),
                    DevOptionDetail("Extra custom kV बॉक्स", "लिस्ट से बाहर के वोल्टेज कॉमा लगाकर जोड़ें।", "'66, 400' लिखने पर 66 kV और 400 kV भी जुड़ जाएँगे।")
                )
            ),
            DevTopicBlock(
                title = "2. Merge TR+BD, Window, JB Note, Skip Types और Sort Order",
                badge = "प्रोसेसिंग और सफाई नियम",
                options = listOf(
                    DevOptionDetail("Merge TR + BD automatically + Window (min)", "ON करने पर पास-पास हुई TR और BD एक वाक्य में मिल जाती हैं। Window=0 का मतलब ठीक एक ही समय, Window=5 का मतलब 5 मिनट के गैप तक मर्ज।", "TR 0500–0520 + BD 0503–0522 और Window=5 → एक ही वाक्य: 0500 to 0522।"),
                    DevOptionDetail("Include JB Feed Note", "जैक बस से फीड होने पर अंत में '(fed by ...)' नोट जुड़ता है।", "बंद करने पर सिर्फ घटना दिखेगी, JB नोट नहीं।"),
                    DevOptionDetail("Skip Event Types चिप्स", "जिन घटनाओं को रिमार्क में नहीं दिखाना (जैसे RO या JB), उन्हें चुन लें।", "RO चुनने पर रोस्टिंग रिमार्क में नहीं आएगी (पर सप्लाई गणना में गिनी जाएगी)।"),
                    DevOptionDetail("Event Order (Time Order / Latest First / By Type)", "वाक्यों का क्रम तय करता है।", "Latest First से सबसे आखिरी घटना ऊपर दिखती है।")
                )
            ),
            DevTopicBlock(
                title = "3. Prefix, Separators, Fallback और 6 आउटपुट टोकन",
                badge = "कॉपी कहाँ काम करेगा — सही अंतर समझें",
                options = listOf(
                    DevOptionDetail("Feeder line prefix", "हर फीडर की लाइन के आगे क्या लगे। खाली छोड़ने पर सिर्फ घटना की लाइन आती है।", "'{feeder} ({kv}kV, CB-{cb}): ' → 'PTPJV (132kV, CB-72): 1230 to 1300 trip'।"),
                    DevOptionDetail("Phrase sep & Feeder sep", "Phrase sep एक फीडर की दो घटनाओं के बीच लगता है; Feeder sep दो अलग फीडरों के बीच।", "Phrase sep='\\n' → हर घटना नई लाइन पर।"),
                    DevOptionDetail("No-event fallback", "जब किसी फीडर में आज कोई घटना न हो। खाली रखने से कुछ नहीं आएगा।", "'Nil' लिखने पर बिना घटना वाले फीडर में 'Nil' दिखेगा।"),
                    DevOptionDetail("Per-kV Line Format (132 / 33 / Other kV अलग फॉर्मेट!)", "हर वोल्टेज ग्रुप की लाइन का अलग स्टाइल सेट करें (खाली = ऊपर वाला Prefix)। प्लेसहोल्डर: {feeder}, {cb}, {kv}, {remark}।", "132 kV: 'CB NO {cb} {feeder} - {remark}' और 33 kV: 'CB-{cb} {feeder}: {remark}'!"),
                    DevOptionDetail("Summary Tokens (Header / Footer / Item / Excel / Meta)", "{allRemarks} (सब), {kv132Remarks} (सिर्फ 132), {kv33Remarks} (सिर्फ 33), {otherKvRemarks} (11/220/बाकी)।", "Text Tpl के Header या Footer में {kv132Remarks} सीधे चलता है।"),
                    DevOptionDetail("Row-only Tokens (Header/Footer में नहीं चलते!)", "{fdRemark} (Feeders Item line या Single Token: Feeders → Feeder Remark) और {evRemark} (Events Item line या Events Token)।", "सिर्फ 1 फीडर के लिए Tokens → Feeders → Feeder Remark → Sirf yahi feeder!")
                ),
                combos = listOf(
                    DevComboExample(
                        title = "WhatsApp जैसा मल्टी-लाइन रिमार्क (बिना अतिरिक्त डैश)",
                        combination = "ALL kV + Phrase sep='\\n' + Prefix खाली + No-event fallback खाली + Single Token fallback='Poori line hata do'",
                        output = "घटना होने पर:\n0420 to 0425 trip\n0430 to 0705 trip and b/d\nघटना न होने पर पूरी लाइन गायब!"
                    )
                )
            )
        )
    )
)

@Composable
internal fun DevanagariTextTplManual() = DevanagariManualView(
    DevTabManual(
        tabTitle = "टेक्स्ट रिपोर्ट टेम्पलेट (Text Tpl) — संपूर्ण गाइड",
        location = "Customize → Text Tpl",
        howItWorks = "WhatsApp या SMS पर भेजने लायक पूरी टेक्स्ट रिपोर्ट यहाँ डिज़ाइन होती है। अब हर टेम्पलेट में 2 मोड मिलते हैं — Item Template (Auto-Loop) और Simple Text (Fixed)। एक साथ कई टेम्पलेट बनाकर New/Copy/Delete कर सकते हैं और Live Preview में तुरंत रिजल्ट देख सकते हैं।",
        connections = "Item Template मोड में चुने गए Sources की हर पंक्ति पर लूप चलता है (इटरेशन + फिक्स्ड दोनों टोकन चलते हैं)। Simple Text मोड बिना लूप के केवल 1 बार बनता है — इसमें केवल Fixed/Meta/SINGLE/ALL/Python Script टोकन चलेंगे; इटरेट होने वाला टोकन या टेबल कॉलम डालने पर Health टैब में पीली WARNING आती है।",
        topics = listOf(
            DevTopicBlock(
                title = "0. नया! दो टेम्पलेट मोड (Item Template बनाम Simple Text)",
                badge = "ज़रूर पढ़ें · Auto-Loop vs Fixed",
                options = listOf(
                    DevOptionDetail("Item Template (Auto-Loop)", "चुने गए Primary Data Source (33 kV, Register, Events, Feeders आदि) की हर पंक्ति पर अपने आप लूप चलाता है। इसमें इटरेट होने वाले कॉलम ({feederDisplay}, {tripSe}, {row_token}) और फिक्स्ड टोकन ({date}, {allRemarks}, {SINGLE}, {ALL}, Script) दोनों आराम से चलते हैं।", "सभी 33 kV फीडरों या सभी ट्रिपिंग की लिस्ट बनानी हो तो Item Template चुनें।"),
                    DevOptionDetail("Simple Text (Fixed · No Auto-Loop)", "इसमें कोई लूप/इटरेशन नहीं होता — रिपोर्ट सिर्फ़ 1 बार सीधी बनती है। Header, Simple Text और Footer में केवल फिक्स्ड मान चलते हैं ({date}, {totalRows}, {mode}, {validCount}, {errorCount}, {historyCount}, {allRemarks}, {kv132Remarks}, {kv33Remarks}, {otherKvRemarks}, Manual Input, SINGLE feeder, ALL/COUNT/TOTAL या बिना-लूप वाला Python Script टोकन)।", "छोटा समरी मैसेज, 1 फीडर का फिक्स्ड अलर्ट या 100% कस्टम फॉर्मेट WhatsApp रिपोर्ट बनाने के लिए।"),
                    DevOptionDetail("इटरेशन वार्निंग (Health Check)", "Simple Text में (या किसी भी टेम्पलेट के Header/Footer में) अगर कोई इटरेट होने वाला टेबल कॉलम (जैसे {feederDisplay}, {cbNo}, {tripSe}) या ROW स्कोप/रो-रिलेटिव टोकन (या फंक्शन कॉल में इटरेटिंग पैरामीटर {fmt(tripSe)}) डालेंगे, तो ऐप खुद अंदाज़ा नहीं लगाती कि किस पंक्ति की वैल्यू रखनी है — तुरंत Health टैब व Live Preview में पीली WARNING दिखाती है!", "वार्निंग ठीक करने के 2 तरीके: (1) Item Template मोड चुनें, या (2) SINGLE / ALL / COUNT / TOTAL / Python Script टोकन से फिक्स्ड वैल्यू निकालकर डालें।")
                ),
                combos = listOf(
                    DevComboExample(
                        title = "सही उपयोग: कौन-सा मोड कब चुनें?",
                        combination = "हर फीडर/ट्रिप की लाइनें → Item Template | सिर्फ़ 1 समरी मैसेज (फिक्स्ड टोकन + Remarks + Script) → Simple Text",
                        output = "बिना गलत रो-डेटा के सटीक रिपोर्ट और Health में 0 वार्निंग!"
                    )
                )
            ),
            DevTopicBlock(
                title = "1. Multi-Template, Sources और 3 हिस्से (Header / Item / Footer)",
                badge = "डेटा कहाँ से उठाएं",
                options = listOf(
                    DevOptionDetail("New / Copy / Delete", "सुबह की रिपोर्ट, 132 kV समरी, और छोटी अलर्ट के अलग-अलग टेम्पलेट सेव रखें।", "'Copy' से पुराने जैसा नया टेम्पलेट 1 सेकंड में बन जाता है।"),
                    DevOptionDetail("Primary row chunein (Item मोड · लूप किसके अनुसार चलेगा)", "अब Primary बदलने के लिए अलग साफ़ चिप लाइन है! जिस चिप पर टैप करेंगे, तुरंत वही Primary बन जाएगा और Item Template उसी की हर पंक्ति पर चलेगा। पहले से Linked सोर्स Primary बनाने पर पुराना Primary अपने आप Linked में चला जाता है (कुछ लॉस्ट नहीं होता)।", "Feeders पर टैप → Item Template Feeders की हर पंक्ति पर चलेगा; 33 kV Report पर टैप → 33 kV Report की हर पंक्ति पर!"),
                    DevOptionDetail("Linked sources (Item मोड · CB नंबर से जुड़ने वाले एक्स्ट्रा सोर्स)", "Primary के अलावा जिन टैब का डेटा चाहिए उन्हें दूसरी चिप लाइन में चुनें। हर Row अपने CB नंबर से जुड़ती है। {feederDisplay} के लिए 33 kV Report (Primary या Linked) चुना होना ज़रूरी है।", "Primary = Feeders + Linked = 33 kV Report → {kv}, {fdRemark} और {feederDisplay} एक साथ उपलब्ध!"),
                    DevOptionDetail("Header Template (ऊपर का हिस्सा)", "रिपोर्ट में सिर्फ 1 बार सबसे ऊपर छपता है। इसमें {date}, {totalRows}, {allRemarks}, {kv132Remarks}, {kv33Remarks}, {otherKvRemarks} और आपके सभी Fixed Custom Tokens चलते हैं (रो-कॉलम डालने पर WARNING मिलेगी)।", "'*Supply Report*\n*Date: {date}*'।"),
                    DevOptionDetail("Item Template (लूप हिस्सा)", "चुने गए Primary सोर्स की हर पंक्ति के लिए दोहराया जाता है। खाली छोड़ दें तो केवल Header + Extra Sections + Footer छपता है।", "'CB-{cbNo} {feederName} {usefulSupply}\\n{fdRemark}'।"),
                    DevOptionDetail("Simple Text Template (केवल Simple मोड में)", "Simple Text मोड चुनने पर Item / Separator / Skip / Sources / Extra Sections की जगह यह एक साफ़ बॉक्स दिखता है जहाँ Fixed Meta चिप्स भी एक टैप में जुड़ जाते हैं।", "'*Date: {date}*\nकुल रो: {totalRows}\n{kv132Remarks}'।"),
                    DevOptionDetail("Item Separator & Footer Template", "हर आइटम के बीच गैप (जैसे \\n या \\n\\n) और रिपोर्ट के अंत में 1 बार छपने वाला हिस्सा।", "Footer में T/F लोड, Roasting और Bus Losses के फिक्स्ड टोकन रखें।")
                )
            ),
            DevTopicBlock(
                title = "2. Extra Item Sections (एक ही रिपोर्ट में कई अलग-अलग सेक्शन!)",
                badge = "नया! मल्टी-सेक्शन रिपोर्ट",
                options = listOf(
                    DevOptionDetail("Add Extra Item Section", "अब 1 ही Text Tpl के अंदर 2, 3 या उससे ज़्यादा अलग Item Template सेक्शन जोड़ सकते हैं—हर सेक्शन का अपना Heading, Source, Item Template, Separator और Include Filter होता है!", "Section 1: 33 kV Feeders (kv = 33) | Section 2: Transformers (name contains MVA) | Section 3: 132 kV Lines (cbNo in list 72,74)!"),
                    DevOptionDetail("Include Filter + Skip Row (22 प्रैक्टिकल फ़िल्टर!)", "अब हर सेक्शन में Include Filter और Skip Row दोनों हैं: =, !=, >, >=, <, <=, between, not between, contains, not contains, starts with, ends with, in list, not in list, regex, empty, not empty, 0 / NIL, not 0 / NIL, is number, not number।", "Field='usefulSupply', Op='between', Value='1800..2359' | Field='cbNo', Op='in list', Value='72,74' | Op='0 / NIL' से खाली/NIL/Free हटाएँ!")
                ),
                combos = listOf(
                    DevComboExample(
                        title = "पूरी सुबह की WhatsApp रिपोर्ट 1 ही टेम्पलेट से",
                        combination = "Header (Date) + Main Item (33 kV Feeders) + Extra Section 1 (Transformers) + Extra Section 2 (132 kV Lines CB 72,74) + Footer (Losses/Roasting)",
                        output = "बिना कॉपी-पेस्ट के पूरा WhatsApp मैसेज अलग-अलग फॉर्मेट में 1 क्लिक में तैयार!"
                    )
                )
            ),
            DevTopicBlock(
                title = "3. Skip Row (IF), REPLACE() और वन-टैप चिप्स",
                badge = "एडवांस कंट्रोल",
                options = listOf(
                    DevOptionDetail("Skip Row शर्त (22 फ़िल्टर)", "जिस पंक्ति पर शर्त सही हो, वह मुख्य Item से बाहर हो जाती है (ऊपर दिए गए सभी 22 ऑपरेटर उपलब्ध हैं)।", "Skip: actualSupply '0 / NIL' → बिना सप्लाई वाले Free फीडर अपने आप हटें!"),
                    DevOptionDetail("{=REPLACE(text, old, new)}", "किसी टोकन के अंदर का शब्द/चिह्न बदलकर छापने के लिए।", "{=REPLACE(remarks, 'trip', 'TR')} → 'trip' की जगह 'TR' दिखेगा।"),
                    DevOptionDetail("Header/Footer के नीचे वन-टैप चिप्स", "{date}, {allRemarks}, {kv132Remarks}, {kv33Remarks}, {otherKvRemarks} एक टैप में जुड़ जाते हैं।", "टाइपिंग की गलती शून्य।")
                ),
                combos = listOf(
                    DevComboExample(
                        title = "100% कस्टम WhatsApp रिपोर्ट (T/F + Roasting + Losses सहित)",
                        combination = "Header में हर CB/TF/Loss के अपने Single व Manual Input टोकन + Remark टोकन (Fallback = 'Poori line hata do') + Item line खाली",
                        output = "बिल्कुल आपके तय किए क्रम, स्पेस और बोल्ड अक्षरों (*...*) में सटीक WhatsApp रिपोर्ट!"
                    )
                )
            )
        )
    )
)

@Composable
internal fun DevanagariHealthManual() = DevanagariManualView(
    DevTabManual(
        tabTitle = "हेल्थ चेक (Health) — संपूर्ण गाइड",
        location = "Customize → Health",
        howItWorks = "यह पूरे ऐप का स्मार्ट डॉक्टर है। जब भी कोई टोकन टूटता है, डुप्लीकेट नाम बनता है, सर्कुलर लूप (A→B→A) फँसता है, रिमार्क/टेक्स्ट टेम्पलेट में गलत प्लेसहोल्डर होता है, या सभी कॉलम छुप जाते हैं—तो यह कारण और समाधान के साथ सीधे उसी टैब का फिक्स बटन देता है।",
        connections = "Tokens, Remarks, Universal Prefix, Text Tpl, Reg Cols, 33kV Cols, Extra Cols, Highlights, Dropdowns, Rules और My Tabs सभी की क्रॉस-चेक जाँच एक जगह।",
        topics = listOf(
            DevTopicBlock(
                title = "1. एरर बनाम वार्निंग (Severity) और क्या-क्या चेक होता है",
                badge = "तुरंत ठीक करने का बटन",
                options = listOf(
                    DevOptionDetail("ERROR (लाल)", "बड़ी गड़बड़ी जिससे रिपोर्ट में गलत मान या खाली आउटपुट आएगा।", "टूटा हुआ {token}, डुप्लीकेट टोकन नाम, गलत Universal Prefix प्लेसहोल्डर, या चक्र (CYCLE)।"),
                    DevOptionDetail("WARNING (पीला)", "जानकारी/सावधानी जो पूरी रिपोर्ट नहीं रोकती लेकिन ध्यान देने लायक है।", "सभी कॉलम छुप गए हैं, Simple Text या Header/Footer में कोई इटरेटिंग टेबल कॉलम/ROW टोकन डाल दिया है, किसी रूल का नाम/टेम्पलेट खाली है, या Required इनपुट अभी खाली है।"),
                    DevOptionDetail("Fix बटन", "किसी भी समस्या पर टैप करते ही ऐप सीधे उसी टैब में ले जाती है जहाँ से वह ठीक होगी।", "Remarks एरर पर टैप → सीधे Remarks टैब खुलेगा।")
                ),
                tip = "बड़ी रिपोर्ट/Excel एक्सपोर्ट करने से पहले Health टैब पर एक बार नज़र डालें—0 Error का मतलब पूरी ऐप एक-दूसरे से सही जुड़ी है।"
            )
        )
    )
)

@Composable
internal fun DevanagariDropdownsAndRulesManual() = DevanagariManualView(
    DevTabManual(
        tabTitle = "ड्रॉपडाउन और कॉलम नियम (Dropdowns & Rules) — संपूर्ण गाइड",
        location = "Customize → Dropdowns और Customize → Rules",
        howItWorks = "Dropdowns में Flag, Type और Side के कोड और उनके पूरे नाम (Full Form) तय होते हैं। Rules टैब में तय होता है कि Events/Feeders के किस कॉलम में कैसी एंट्री वैध (Valid) होगी और ग़लती पर कौन-सा संदेश दिखेगा।",
        connections = "Events के ड्रॉपडाउन चिप्स → Remarks में {flagFull}/{typeFull} → Events वैलिडेशन और Check कॉलम → Health चेक।",
        topics = listOf(
            DevTopicBlock(
                title = "1. Dropdowns टैब (Flag, Type, Side)",
                badge = "कोड + पूरा नाम",
                options = listOf(
                    DevOptionDetail("Flag (जैसे oc, ef, ar)", "नए रिले फ्लैग कोड जोड़ें और उनका Full Form लिखें।", "Code='dr', Full Form='Differential Relay' → {flagFull} में पूरा नाम आएगा।"),
                    DevOptionDetail("Type (TR, BD, TRBD, SD, RO, OP, FR, JB + कस्टम)", "अपना नया घटना प्रकार जोड़ सकते हैं और उसका व्यवहार (जैसे TR जैसा या RO जैसा) चुन सकते हैं।", "कस्टम Type='MN' (Maintenance)।"),
                    DevOptionDetail("Side (D / T)", "एंड कोड और उनका पूरा अर्थ (Distribution / Transmission)।", "Side=D → Remarks में 'd' end।")
                )
            ),
            DevTopicBlock(
                title = "2. Rules टैब (कॉलम वैलिडेशन नियम)",
                badge = "ग़लत एंट्री तुरंत पकड़ें",
                options = listOf(
                    DevOptionDetail("Allowed Mode (ANY / DIGITS / LETTERS / ALPHANUMERIC / TIME आदि)", "कॉलम में सिर्फ किस प्रकार के अक्षर मान्य हों।", "CB पर DIGITS या ALPHANUMERIC रखने से गलत सिंबल पकड़े जाएँगे।"),
                    DevOptionDetail("Required (ज़रुरी) और Min / Max Length", "खाली छोड़ने पर या तय लंबाई से कम/ज़्यादा लिखने पर लाल एरर।", "Se/Tak पर Min=4, Max=4 → '505' लिखते ही एरर।"),
                    DevOptionDetail("Custom Regex + Custom Error Message", "अपना खुद का पैटर्न और अपनी भाषा में एरर संदेश।", "Regex='^[0-9]+$', Message='सिर्फ अंक भरें'।")
                ),
                combos = listOf(
                    DevComboExample(
                        title = "सख्त समय और फ्लैग जाँच",
                        combination = "Se/Tak: Required=ON, Min=4, Max=4 | Flag: Dropdown में सिर्फ मान्य कोड",
                        output = "टाइपिंग की एक छोटी गलती भी Report बनने से पहले Events में लाल पकड़ ली जाती है।"
                    )
                )
            )
        )
    )
)
