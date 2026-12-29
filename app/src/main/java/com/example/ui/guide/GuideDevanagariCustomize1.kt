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
                    DevOptionDetail("Flag / Side / Min / CB / Event Remark बॉक्स", "अपना सैंपल डेटा बदलकर अवधि (Min), साइड (D/T), फ्लैग (oc/ef), CB नंबर और Events Remark ({remarkReason}) के साथ रिमार्क आउटपुट लाइव जाँचें।", "Event Remark = 'इंसुलेटर पंचर' लिखते ही '{remarkReason}' में दिखने लगेगा।")
                )
            ),
            DevTopicBlock(
                title = "2. प्लेसहोल्डर्स (Placeholders) — ठीक कर्सर की जगह जोड़ें",
                badge = "14 बिल्ट-इन + आपके कस्टम प्लेसहोल्डर्स",
                summary = "किसी भी प्लेसहोल्डर चिप या 'Insert Token' पर टैप करने पर वह आख़िर में जुड़ने की बजाय ठीक आपके कर्सर वाली जगह (Cursor Position) पर जुड़ता है।",
                options = listOf(
                    DevOptionDetail("{range} / {remarkSe} / {remarkTak} / {remarkDur}", "समय सीमा (0500 to 0530), शुरू समय (0500), खत्म समय (0530), और अवधि (0030)। {range} का फॉर्मेट अब Customize → Rules → Engine & Range से बदला जा सकता है!", "'{range} trip' → '0500 to 0530 trip'।"),
                    DevOptionDetail("{remarkFlag} व {flagFull}", "छोटा कोड (oc) या Dropdowns में भरा पूरा नाम (Over Current)।", "'{flagFull}' → 'Over Current'।"),
                    DevOptionDetail("{remarkReason} (Events Remark प्लेसहोल्डर)", "Events के 'Remark' (Col G) कॉलम का टेक्स्ट किसी भी remark template या custom rule में कहीं भी जोड़ने के लिए।", "'{range} b/d {remarkReason}' → '0430 to 0705 b/d जंपर टूटा'।"),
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
        howItWorks = "अब Text Tpl में दो अलग टैब/मोड (Item और Simple) हटा दिए गए हैं। अब केवल एक ही यूनिफ़ाइड Text Tpl एडिटर है, जिसमें आप ज़रूरत के अनुसार कितने भी Simple Box और Item Box जोड़, हटा और ऊपर-नीचे (↑/↓) कर सकते हैं। कम से कम 1 बॉक्स हमेशा रहता है और नया टेम्पलेट डिफ़ॉल्ट रूप से 1 Simple Box के साथ बनता है।",
        connections = "हर बॉक्स ऊपर से नीचे (Top → Bottom) उसी क्रम में आउटपुट बनाता है। हर Item Box अपने चुने गए Primary + Linked Sources (CB से जुड़े) की unique keys (cbNo, regCbNo, evCbNo, fdCbNo) पर चलता है। Simple Box और Item Box की Heading पूरी तरह non-iterating (fixed) होती हैं—इनमें iterable टोकन या टेबल कॉलम डालने पर Health और Export में तुरंत लाल ERROR आता है।",
        topics = listOf(
            DevTopicBlock(
                title = "0. यूनिफ़ाइड बॉक्स सिस्टम (Add / Remove / Reorder)",
                badge = "1 ही एडिटर · कम से कम 1 बॉक्स",
                options = listOf(
                    DevOptionDetail("एक ही Text Tpl — दो बॉक्स प्रकार", "अब पूरा टेम्पलेट चुनने के लिए मोड बदलने की ज़रूरत नहीं। एक ही रिपोर्ट में आप केवल Simple Box, केवल Item Box, या दोनों का मिक्स (जैसे Simple → Item → Simple → Item → Simple) बना सकते हैं।", "Header के लिए Simple Box #1 + 33kV के लिए Item Box #2 + नोट के लिए Simple Box #3 + Transformers के लिए Item Box #4 + Footer के लिए Simple Box #5।"),
                    DevOptionDetail("एक से ज़्यादा बॉक्स जोड़ें (+ Simple Box / + Item Box)", "नीचे दिए गए दो बटनों से जितने चाहें उतने Simple Box और Item Box जोड़ सकते हैं।", "33 kV फीडर, 132 kV लाइन और Transformers के लिए 3 अलग-अलग Item Box एक ही रिपोर्ट में!"),
                    DevOptionDetail("↑ / ↓ क्रम बदलें और Delete नियम", "हर बॉक्स पर ऊपर/नीचे (↑/↓) और Delete बटन हैं। सुरक्षा के लिए कम से कम 1 बॉक्स हमेशा बना रहता है—जब केवल 1 बॉक्स बचे तो Delete बटन बंद हो जाता है।", "गलती से भी पूरा टेम्पलेट खाली नहीं होगा।"),
                    DevOptionDetail("डिफ़ॉल्ट नया टेम्पलेट & New / Copy / Delete", "'New' दबाने पर नया टेम्पलेट 1 डिफ़ॉल्ट Simple Box ('*Date: {date}*') के साथ बनता है। 'Copy' से पुराने सभी बॉक्स समेत तुरंत नया टेम्पलेट बन जाता है।", "Live Text Report Preview में हर बदलाव का आउटपुट तुरंत ऊपर दिखता है।")
                ),
                combos = listOf(
                    DevComboExample(
                        title = "पूरी सुबह की WhatsApp रिपोर्ट 1 ही टेम्पलेट में",
                        combination = "Simple Box (Date/Title) + Item Box (33 kV Feeders) + Item Box (132 kV Lines CB 72,74) + Simple Box (Losses/Remarks/Footer)",
                        output = "ऊपर से नीचे बिल्कुल आपके तय क्रम में एक क्लिक में तैयार WhatsApp रिपोर्ट!"
                    )
                )
            ),
            DevTopicBlock(
                title = "1. Simple Box की विशेषताएँ (Fixed · बिना लूप)",
                badge = "1 बार प्रिंट होता है",
                options = listOf(
                    DevOptionDetail("कोई लूप (Iteration) नहीं", "Simple Box पूरी रिपोर्ट में केवल 1 बार सीधा छपता है—इसे बार-बार दोहराया नहीं जाता।", "Header, Footer, रिपोर्ट का टाइटल, समरी मैसेज, फिक्स्ड अलर्ट या नोट्स बनाने के लिए सबसे सही।"),
                    DevOptionDetail("किन-किन टोकन का समर्थन है?", "Fixed Meta ({date}, {totalRows}, {mode}, {validCount}, {errorCount}, {historyCount}), Universal Remarks ({allRemarks}, {kv132Remarks}, {kv33Remarks}, {otherKvRemarks}), Manual Input, SINGLE, ALL, COUNT, TOTAL और बिना-लूप वाला Python Script टोकन।", "'*Supply Report*\nDate: {date}\n{kv132Remarks}\n{my_fixed_token}'।"),
                    DevOptionDetail("वन-टैप Fixed Chips + Insert Token", "बॉक्स के नीचे तुरंत टैप करके Meta और Universal Remarks टोकन जोड़ने की सुविधा मिलती है, और 'Insert Token' से सेव्ड कस्टम टोकन जोड़ सकते हैं।", "टाइपिंग की गलती शून्य।"),
                    DevOptionDetail("Strict Iteration-Only ERROR सुरक्षा", "यदि आप Simple Box में कोई iterable टेबल कॉलम ({feederDisplay}, {cbNo}, {regCbNo}, {evCbNo}, {fdCbNo}, {tripSe}), ROW-scope टोकन, या {fmt(tripSe)} डालते हैं तो Health टैब और Export में तुरंत लाल ERROR आएगा और Export रुक जाएगा!", "फिक्स्ड वैल्यू चाहिए तो SINGLE / ALL / COUNT / TOTAL / Python Script टोकन का उपयोग करें।"),
                    DevOptionDetail("असीमित संख्या & खाली बॉक्स ऑटो-स्किप", "आप एक से ज़्यादा Simple Box जोड़कर रिपोर्ट को अलग-अलग हिस्सों (जैसे Top Header, Mid Note, Bottom Footer) में बाँट सकते हैं। खाली Simple Box आउटपुट में कोई फालतू लाइन नहीं छोड़ता।", "जरूरत न हो तो भी Clean आउटपुट।")
                )
            ),
            DevTopicBlock(
                title = "2. Item Box की विशेषताएँ (Auto-Loop · पंक्ति-दर-पंक्ति)",
                badge = "हर Row पर दोहराया जाता है",
                options = listOf(
                    DevOptionDetail("Auto-Loop (Primary Row Source)", "हर Item Box का अपना अलग Primary Data Source होता है (33 kV Report, Register, Events, Feeders, Inputs, Tokens, Meta या कोई Custom Tab)। बॉक्स का टेम्पलेट उस Source की हर Row पर अपने आप दोहराया जाता है।", "हर 33 kV फीडर या हर ट्रिपिंग इवेंट की लाइन अपने आप बन जाती है।"),
                    DevOptionDetail("Linked Sources (CB नंबर से Join)", "Primary के अलावा जितने चाहें Linked Sources चुन सकते हैं—हर Row अपने CB नंबर से जुड़ती है। {feederDisplay} के लिए 33 kV Report (Primary या Linked) चुनें।", "Primary = Feeders + Linked = 33 kV Report → {kv}, {fdRemark} और {feederDisplay} एक साथ उपलब्ध!"),
                    DevOptionDetail("Strict Unique Keys नियम", "single-source और multi-source दोनों में हर Source की अपनी unique key ही चलेगी — 33 kV: {cbNo}, Register: {regCbNo}, Events: {evCbNo}, Feeders: {fdCbNo}।", "एक ही टोकन/की का दो जगह टकराव कभी नहीं होता।"),
                    DevOptionDetail("Optional Heading / Title (Fixed)", "हर Item Box में वैकल्पिक Heading होती है जो लूप के ठीक ऊपर 1 बार छपती है। अगर फ़िल्टर के बाद कोई भी Row न बचे तो Heading भी अपने आप छुप जाती है। (ध्यान: Heading non-iterating है—इसमें केवल Fixed टोकन चलेंगे, iterable टोकन पर लाल ERROR आएगा।)", "Heading: '*132 kV Lines:*' → Row होने पर ही ऊपर छपेगी।"),
                    DevOptionDetail("Include Filter + Skip Row (22 ऑपरेटर)", "कोलैप्सिबल 'Include / Skip Filters' में दोनों शर्तें मिलती हैं: =, !=, >, >=, <, <=, between, not between, contains, not contains, starts with, ends with, in list, not in list, regex, empty, not empty, 0 / NIL, not 0 / NIL, is number, not number।", "Include: kv = 33 | Skip: actualSupply '0 / NIL' | Field='fdCbNo', Op='in list', Value='72,74'।"),
                    DevOptionDetail("Item Separator और सभी टोकन की आज़ादी", "हर Item Box का अपना अलग Item Separator (जैसे \\n, \\n\\n, या ', ') होता है। Item Template के अंदर Iterating कॉलम ({feederDisplay}, {tripSe}, ROW टोकन) और Fixed टोकन ({date}, {allRemarks}, SINGLE, Script) दोनों चलते हैं।", "एक बॉक्स को कॉमा-सेपरेटेड और दूसरे को नई लाइन में रख सकते हैं।")
                )
            ),
            DevTopicBlock(
                title = "3. एडवांस टिप: {=REPLACE()} और Export Guard",
                badge = "स्मार्ट फॉर्मेटिंग",
                options = listOf(
                    DevOptionDetail("{=REPLACE(text, old, new)}", "किसी टोकन या कॉलम के अंदर का शब्द/चिह्न बदलकर छापने के लिए Simple Box या Item Box दोनों में काम करता है।", "{=REPLACE(remarks, 'trip', 'TR')} → 'trip' की जगह 'TR' दिखेगा।"),
                    DevOptionDetail("Export Safety + Token Sync", "किसी टोकन का नाम बदलने पर सभी Simple Box और Item Box (Text, Heading, Item Template, Filter/Skip Value) में नाम अपने आप अपडेट होता है, और Export से पहले Health चेक हर बॉक्स की जाँच करता है।", "Backup / Restore में भी सभी बॉक्स पूरी तरह सुरक्षित रहते हैं।")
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
        connections = "Tokens, Remarks, Universal Prefix, Text Tpl (Simple Box + Item Box), Reg Cols, 33kV Cols, Extra Cols, Highlights, Dropdowns, Rules और My Tabs सभी की क्रॉस-चेक जाँच एक जगह।",
        topics = listOf(
            DevTopicBlock(
                title = "1. एरर बनाम वार्निंग (Severity) और क्या-क्या चेक होता है",
                badge = "तुरंत ठीक करने का बटन",
                options = listOf(
                    DevOptionDetail("ERROR (लाल)", "बड़ी गड़बड़ी जिससे रिपोर्ट में गलत मान या खाली आउटपुट आएगा और Export रुकेगा।", "टूटा हुआ {token}, डुप्लीकेट टोकन नाम, चक्र (CYCLE), गलत Universal Prefix प्लेसहोल्डर, या Simple Box / Item Box Heading / PDF Summary Title / Tab Export Header में iterable टोकन या टेबल कॉलम डालना।"),
                    DevOptionDetail("WARNING (पीला)", "जानकारी/सावधानी जो पूरी रिपोर्ट नहीं रोकती लेकिन ध्यान देने लायक है।", "सभी कॉलम छुप गए हैं, किसी रूल का नाम/टेम्पलेट खाली है, या Required इनपुट अभी खाली है।"),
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
                    DevOptionDetail("कारण / Reason (पहले Side · D / T)", "Events Col F 'कारण (Reason)' के ड्रॉपडाउन कोड और पूरा अर्थ। यही मान डिफ़ॉल्ट रूप से Register BD/SD/RO 'कारण' कॉलम में भी जाता है और Remarks में {sideEnd} बनाता है।", "D → Distribution, T → Transmission (अपनी नई एंट्री भी जोड़ सकते हैं)।")
                )
            ),
            DevTopicBlock(
                title = "2. Rules टैब — 4 सब-टैब (पूरे इंजन का कंट्रोल आपके हाथ में!)",
                badge = "Default व्यवहार सुरक्षित + पूरा कस्टमाइजेशन",
                options = listOf(
                    DevOptionDetail("Column Rules (8 कॉलम: cbNo, se, flag, tak, type, side, reason, jackBusCb)", "हर Events कॉलम के लिए Allowed Mode, Required, Min/Max Length, Custom Regex, Custom Error Message और क्रॉस-कॉलम शर्त (requiredWithColumns + Dropdown value filter: Any/All/Single/Multiple)। नए dropdown options ऑटो-सिंक होते हैं!", "उदाहरण: अगर 'type' में BD या TRBD चुना हो तो 'reason' (Remark) और 'side' ज़रूरी हों!"),
                    DevOptionDetail("Engine & Range ({range} फॉर्मेट + कोर नियम)", "{range} टोकन का पूरा कंट्रोल (template, onlySeTemplate, onlyTakTemplate, emptyText, showDuration, durationTemplate — लाइव प्रीव्यू के साथ), dayMinutes (1440), midnightRollover, allowSe2400, treatTak0000As2400, defaultScheduledSupply (24), nilLabel (NIL), Reason लेबल्स, includeRosterInUsefulSupply, jackBusUsesFeedEvents, includeJbEventsIn33Kv, mergeTrBdIn33Kv, supplyMinClamp/MaxClamp।", "{range} को '{se}-{tak}' या '({dur})' सहित तुरंत बदलें — Remarks और हर रिपोर्ट में ऑटो-सिंक!"),
                    DevOptionDetail("Register Calc (सभी 20 सब-कॉलम की गणना + Live Default Rule + Attach Remark)", "हर ब्लॉक पर अब साफ़ लिखा होता है कि अभी कौन-सा Default नियम लागू है। BD/SD/RO 'कारण' (bdReason, sdReason, roReason) में डिफ़ॉल्ट रूप से Events Col F 'कारण (Reason)' आता है। इनमें अलग 'Events Remark (Col G) attach karein' स्विच + Separator भी दिया गया है! मोड: DEFAULT, FORMULA, EVENT_FIELD (कारण / Remark / कारण+Remark), STATIC, SUM_TYPES, SUBTRACT_TYPES, SUBTRACT_FROM_DAY।", "bdReason पर Attach Remark ON + sep=' - ' → 'D - जंपर टूटा'।"),
                    DevOptionDetail("33kV Calc (5 मुख्य रिपोर्ट कॉलम + Live Default Rule)", "scheduledSupply, actualSupply, compensated, reason, remarks — हर ब्लॉक पर अब लाइव Default नियम साफ़ दिखता है (dayMinutes, JB formula, clamp, reason labels, merge)। मोड: DEFAULT, FORMULA, STATIC और Format (RAW/HHMM/DOT/MINUTES)।", "उदाहरण: actualSupply = ROUND((dayMinutes - outageMins) / 60, 2)।"),
                    DevOptionDetail("Formula Engine के ऑपरेटर्स और फ़ंक्शंस", "गणित: + - * / % | तुलना: == != < <= > >= | लॉजिक: and, or, not | फ़ंक्शंस: MIN, MAX, SUM, AVG, ABS, ROUND, FLOOR, CEIL, CLAMP, IF, DUR, HHMM, DOT, CONCAT, LEN, UPPER, LOWER, COALESCE।", "गलत फ़ॉर्मूला लिखने पर तुरंत लाल सिंटैक्स संकेत मिलता है।")
                ),
                combos = listOf(
                    DevComboExample(
                        title = "क्रॉस-कॉलम जाँच (requiredWithColumns)",
                        combination = "type में BD या TRBD हो → se, tak और side ज़रूरी चुनें | Remark (Col G) में डेटा हो → type ज़रूरी चुनें",
                        output = "यदि कोई भी ज़रूरी कॉलम खाली रह जाए तो Events की Check सेल में तुरंत CHECK एरर फ्लैग दिखता है।"
                    ),
                    DevComboExample(
                        title = "रोस्टिंग छोड़कर सप्लाई निकालना (Custom Formula)",
                        combination = "Register Calc → usefulSupply → FORMULA: dayMinutes - outageNoRo (Format: HHMM)",
                        output = "Register और उससे जुड़ी रिपोर्ट में उपयोगी आपूर्ति बिना RO घटाए लाइव कैलकुलेट होगी।"
                    )
                ),
                tip = "सभी Engine नियम डिफ़ॉल्ट रूप से ऐप के पुराने व्यवहार पर सेट होते हैं। 'Defaults' बटन दबाकर कभी भी सब रीसेट किया जा सकता है। सारे नियम Backup JSON में भी सुरक्षित रहते हैं।"
            )
        )
    )
)
