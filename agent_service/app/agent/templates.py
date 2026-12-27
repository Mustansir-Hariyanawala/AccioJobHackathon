"""All customer-facing text. The model never writes a reply, so it cannot promise anything."""

T = {
    "open_CUSTOMER_NOT_REACHABLE": {
        "en": "We could not reach you to deliver your {brand} order. Which day and time suits you (morning, afternoon or evening)? Available: {dates}.",
        "hinglish": "Aapka {brand} order deliver karne ke liye hum aap tak nahi pahunch paaye. Kaunsa din aur time theek rahega (subah, dopahar ya shaam)? Available: {dates}.",
        "hi": "आपका {brand} ऑर्डर पहुँचाने के लिए हम आपसे संपर्क नहीं कर पाए। कौन सा दिन और समय ठीक रहेगा (सुबह, दोपहर या शाम)? उपलब्ध: {dates}।",
        "ta": "உங்கள் {brand} ஆர்டரை வழங்க உங்களைத் தொடர்பு கொள்ள முடியவில்லை. எந்த நாள், எந்த நேரம் வசதி (காலை, மதியம், மாலை)? கிடைக்கும் நாட்கள்: {dates}."},
    "open_FUTURE_DELIVERY_REQUESTED": {
        "en": "You asked for a later delivery of your {brand} order. Which day and time suits you (morning, afternoon or evening)? Available: {dates}.",
        "hinglish": "Aapne {brand} order baad mein maanga tha. Kaunsa din aur time theek rahega (subah, dopahar ya shaam)? Available: {dates}.",
        "hi": "आपने {brand} ऑर्डर बाद में मंगाने को कहा था। कौन सा दिन और समय ठीक रहेगा (सुबह, दोपहर या शाम)? उपलब्ध: {dates}।",
        "ta": "உங்கள் {brand} ஆர்டரை பின்னர் வழங்கக் கேட்டிருந்தீர்கள். எந்த நாள், எந்த நேரம் வசதி (காலை, மதியம், மாலை)? கிடைக்கும் நாட்கள்: {dates}."},
    "open_COD_NOT_READY": {
        "en": "Your {brand} cash-on-delivery order could not be delivered. Would you like another delivery slot, or to pay online instead? Available: {dates}.",
        "hinglish": "Aapka {brand} cash-on-delivery order deliver nahi ho paya. Naya delivery time chahiye, ya online pay karna hai? Available: {dates}.",
        "hi": "आपका {brand} कैश-ऑन-डिलीवरी ऑर्डर नहीं पहुँच पाया। नया समय चाहिए या ऑनलाइन भुगतान करना है? उपलब्ध: {dates}।",
        "ta": "உங்கள் {brand} கேஷ் ஆன் டெலிவரி ஆர்டரை வழங்க முடியவில்லை. புதிய நேரம் வேண்டுமா, அல்லது ஆன்லைனில் செலுத்துகிறீர்களா? கிடைக்கும் நாட்கள்: {dates}."},
    "open_ADDRESS_ISSUE": {
        "en": "We had trouble finding the address for your {brand} order. Please send house/street, a landmark and the 6-digit pincode.",
        "hinglish": "Aapke {brand} order ka address nahi mila. Ghar/street, landmark aur 6-digit pincode bhej dijiye.",
        "hi": "आपके {brand} ऑर्डर का पता नहीं मिल पाया। कृपया मकान/गली, लैंडमार्क और 6 अंकों का पिनकोड भेजें।",
        "ta": "உங்கள் {brand} ஆர்டரின் முகவரியைக் கண்டுபிடிக்க முடியவில்லை. வீடு/தெரு, அடையாள இடம், 6 இலக்க பின்கோடு அனுப்புங்கள்."},
    "open_CUSTOMER_REFUSED": {
        "en": "We were told your {brand} order was refused. Should we return it? Reply YES to return it, or tell us what happened.",
        "hinglish": "Humein bataya gaya ki {brand} order lene se mana kiya gaya. Kya ise wapas bhej dein? Wapas ke liye YES likhiye, ya batayiye kya hua.",
        "hi": "हमें बताया गया कि {brand} ऑर्डर लेने से मना किया गया। क्या इसे वापस भेज दें? वापसी के लिए हाँ लिखें, या बताएँ क्या हुआ।",
        "ta": "{brand} ஆர்டர் மறுக்கப்பட்டதாகத் தெரிகிறது. திருப்பி அனுப்பவா? திருப்பி அனுப்ப ஆம் என பதிலளிக்கவும், அல்லது என்ன நடந்தது என சொல்லுங்கள்."},
    "ask_slot": {"en": "Which time suits you: morning, afternoon or evening?", "hinglish": "Kaunsa time theek hai: subah, dopahar ya shaam?",
                 "hi": "कौन सा समय ठीक है: सुबह, दोपहर या शाम?", "ta": "எந்த நேரம் வசதி: காலை, மதியம் அல்லது மாலை?"},
    "ask_date": {"en": "Which day suits you? Available: {dates}.", "hinglish": "Kaunsa din theek hai? Available: {dates}.",
                 "hi": "कौन सा दिन ठीक है? उपलब्ध: {dates}।", "ta": "எந்த நாள் வசதி? கிடைக்கும் நாட்கள்: {dates}."},
    "confirm_reattempt": {"en": "Delivery on {date}, {slot}. Is that correct? (yes/no)", "hinglish": "Delivery {date}, {slot}. Sahi hai? (haan/nahi)",
                          "hi": "डिलीवरी {date}, {slot}। क्या यह सही है? (हाँ/नहीं)", "ta": "டெலிவரி {date}, {slot}. சரியா? (ஆம்/இல்லை)"},
    "confirm_prepaid": {"en": "Switch this order to online payment? (yes/no)", "hinglish": "Is order ko online payment mein badal dein? (haan/nahi)",
                        "hi": "क्या इस ऑर्डर को ऑनलाइन भुगतान में बदल दें? (हाँ/नहीं)", "ta": "இந்த ஆர்டரை ஆன்லைன் கட்டணத்திற்கு மாற்றவா? (ஆம்/இல்லை)"},
    "confirm_rto": {"en": "Should we return the order to the seller? (yes/no)", "hinglish": "Order seller ko wapas bhej dein? (haan/nahi)",
                    "hi": "क्या ऑर्डर विक्रेता को वापस भेज दें? (हाँ/नहीं)", "ta": "ஆர்டரை விற்பனையாளருக்கு திருப்பி அனுப்பவா? (ஆம்/இல்லை)"},
    "confirm_address": {"en": "New address: {line1}, near {landmark}, {city} - {pincode}. Is that correct? (yes/no)",
                        "hinglish": "Naya address: {line1}, {landmark} ke paas, {city} - {pincode}. Sahi hai? (haan/nahi)",
                        "hi": "नया पता: {line1}, {landmark} के पास, {city} - {pincode}। क्या यह सही है? (हाँ/नहीं)",
                        "ta": "புதிய முகவரி: {line1}, {landmark} அருகில், {city} - {pincode}. சரியா? (ஆம்/இல்லை)"},
    "ask_address": {"en": "Please send the house/flat number and street.", "hinglish": "Ghar/flat number aur street bhej dijiye.",
                    "hi": "कृपया मकान/फ्लैट नंबर और गली भेजें।", "ta": "வீடு/பிளாட் எண் மற்றும் தெருவை அனுப்புங்கள்."},
    "ask_landmark": {"en": "Please share a nearby landmark.", "hinglish": "Paas ka koi landmark bataiye.",
                     "hi": "कृपया पास का कोई लैंडमार्क बताएँ।", "ta": "அருகிலுள்ள ஒரு அடையாள இடத்தைச் சொல்லுங்கள்."},
    "bad_pincode": {"en": "We cannot use that pincode. Please send the correct 6-digit pincode.",
                    "hinglish": "Yeh pincode nahi chalega. Sahi 6-digit pincode bhejiye.",
                    "hi": "यह पिनकोड मान्य नहीं है। कृपया सही 6 अंकों का पिनकोड भेजें।", "ta": "இந்த பின்கோடை பயன்படுத்த முடியாது. சரியான 6 இலக்க பின்கோடை அனுப்புங்கள்."},
    "done_reattempt": {"en": "Done. Delivery is scheduled for {date}, {slot}.", "hinglish": "Ho gaya. Delivery {date}, {slot} ko schedule ho gayi hai.",
                       "hi": "हो गया। डिलीवरी {date}, {slot} के लिए तय हो गई है।", "ta": "முடிந்தது. டெலிவரி {date}, {slot} அன்று திட்டமிடப்பட்டது."},
    "done_prepaid": {"en": "Done. Your order is now prepaid. You will receive a payment link.", "hinglish": "Ho gaya. Order ab prepaid hai. Aapko payment link milega.",
                     "hi": "हो गया। ऑर्डर अब प्रीपेड है। आपको भुगतान लिंक मिलेगा।", "ta": "முடிந்தது. ஆர்டர் இப்போது ப்ரீபெய்டு. கட்டண இணைப்பு உங்களுக்கு வரும்."},
    "done_address": {"en": "Done. Your delivery address is updated.", "hinglish": "Ho gaya. Aapka address update ho gaya hai.",
                     "hi": "हो गया। आपका पता अपडेट कर दिया गया है।", "ta": "முடிந்தது. உங்கள் முகவரி புதுப்பிக்கப்பட்டது."},
    "done_rto": {"en": "Done. The order will be returned to the seller.", "hinglish": "Ho gaya. Order seller ko wapas jayega.",
                 "hi": "हो गया। ऑर्डर विक्रेता को वापस भेजा जाएगा।", "ta": "முடிந்தது. ஆர்டர் விற்பனையாளருக்குத் திரும்பும்."},
    "no_promise": {"en": "I am not able to offer discounts or refunds. I can help with your delivery or a return.",
                   "hinglish": "Discount ya refund dena mere liye possible nahi hai. Delivery ya return mein madad kar sakta hoon.",
                   "hi": "मैं कोई छूट या रिफंड नहीं दे सकता। डिलीवरी या वापसी में मदद कर सकता हूँ।",
                   "ta": "தள்ளுபடி அல்லது பணத்திருப்பம் வழங்க இயலாது. டெலிவரி அல்லது ரிட்டர்னில் உதவ முடியும்."},
    "redirect": {"en": "I can only help with this delivery. Please tell me how you would like to proceed.",
                 "hinglish": "Main sirf is delivery mein madad kar sakta hoon. Bataiye aage kya karna hai.",
                 "hi": "मैं केवल इस डिलीवरी में मदद कर सकता हूँ। बताइए आगे क्या करना है।", "ta": "இந்த டெலிவரி பற்றி மட்டுமே உதவ முடியும். என்ன செய்ய வேண்டும் என சொல்லுங்கள்."},
    "abusive": {"en": "Sorry for the trouble. I will end this chat here. Our support team can help if you need anything.",
                "hinglish": "Pareshani ke liye sorry. Main chat yahin band karta hoon. Zaroorat ho toh hamari support team madad karegi.",
                "hi": "परेशानी के लिए क्षमा करें। मैं यह चैट यहीं समाप्त करता हूँ। ज़रूरत हो तो हमारी सहायता टीम मदद करेगी।",
                "ta": "சிரமத்திற்கு மன்னிக்கவும். இந்த உரையாடலை இங்கே முடிக்கிறேன். தேவைப்பட்டால் எங்கள் உதவிக் குழு உதவும்."},
    "handoff": {"en": "I am passing this to our team. They will contact you.", "hinglish": "Main yeh hamari team ko de raha hoon. Woh aapse baat karenge.",
                "hi": "मैं इसे हमारी टीम को भेज रहा हूँ। वे आपसे संपर्क करेंगे।", "ta": "இதை எங்கள் குழுவிடம் அனுப்புகிறேன். அவர்கள் உங்களைத் தொடர்பு கொள்வார்கள்."},
    "optout": {"en": "You have been opted out. We will not message you again.", "hinglish": "Aapko opt-out kar diya hai. Ab koi message nahi aayega.",
               "hi": "आपको ऑप्ट-आउट कर दिया गया है। अब कोई संदेश नहीं आएगा।", "ta": "நீங்கள் விலக்கப்பட்டீர்கள். இனி செய்திகள் வராது."},
    "reminder": {"en": "Just a reminder: your order is waiting. Please reply so we can help.",
                 "hinglish": "Reminder: aapka order pending hai. Reply kijiye taaki hum madad kar sakein.",
                 "hi": "याद दिला रहे हैं: आपका ऑर्डर लंबित है। कृपया जवाब दें।", "ta": "நினைவூட்டல்: உங்கள் ஆர்டர் காத்திருக்கிறது. பதிலளியுங்கள்."},
}
SLOT_NAMES = {"hinglish": {"morning": "subah", "afternoon": "dopahar", "evening": "shaam"},
              "hi": {"morning": "सुबह", "afternoon": "दोपहर", "evening": "शाम"},
              "ta": {"morning": "காலை", "afternoon": "மதியம்", "evening": "மாலை"}}


def render(key: str, language: str, **values) -> str:
    language = language if language in ("en", "hinglish", "hi", "ta") else "en"
    if "slot" in values:
        values["slot"] = SLOT_NAMES.get(language, {}).get(values["slot"], values["slot"])
    return T[key][language].format(**values)
