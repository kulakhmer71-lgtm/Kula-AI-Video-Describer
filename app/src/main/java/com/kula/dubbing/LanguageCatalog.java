package com.kula.dubbing;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** The exact 81 reference locales; recognizer codes are Whisper.cpp v1.9.6 language IDs. */
public final class LanguageCatalog {
  public static final class LanguageOption {
    public final String name, flag, localeTag, translationCode, recognizerCode;
    private LanguageOption(String n,String f,String t,String c,String r){name=n;flag=f;localeTag=t;translationCode=c;recognizerCode=r;}
    public String displayName(){return flag+" "+name+" ("+localeTag+")";}
  }
  private static final List<LanguageOption> LANGUAGES;
  static {
    List<LanguageOption> items=new ArrayList<>();
    items.add(new LanguageOption("Chinese (Mandarin)","🇨🇳","zh-CN","zh","zh"));
    items.add(new LanguageOption("Chinese (Taiwan)","🇹🇼","zh-TW","zh","zh"));
    items.add(new LanguageOption("English (AU)","🇦🇺","en-AU","en","en"));
    items.add(new LanguageOption("English (UK)","🇬🇧","en-GB","en","en"));
    items.add(new LanguageOption("English (US)","🇺🇸","en-US","en","en"));
    items.add(new LanguageOption("French (CA)","🇨🇦","fr-CA","fr","fr"));
    items.add(new LanguageOption("French (FR)","🇫🇷","fr-FR","fr","fr"));
    items.add(new LanguageOption("German","🇩🇪","de-DE","de","de"));
    items.add(new LanguageOption("Hindi","🇮🇳","hi-IN","hi","hi"));
    items.add(new LanguageOption("Italian","🇮🇹","it-IT","it","it"));
    items.add(new LanguageOption("Japanese","🇯🇵","ja-JP","ja","ja"));
    items.add(new LanguageOption("Korean","🇰🇷","ko-KR","ko","ko"));
    items.add(new LanguageOption("Portuguese (BR)","🇧🇷","pt-BR","pt","pt"));
    items.add(new LanguageOption("Spanish (ES)","🇪🇸","es-ES","es","es"));
    items.add(new LanguageOption("Spanish (US)","🇲🇽","es-US","es","es"));
    items.add(new LanguageOption("Afrikaans","🇿🇦","af-ZA","af","af"));
    items.add(new LanguageOption("Akan (Twi)","🇬🇭","ak-GH","ak",null));
    items.add(new LanguageOption("Albanian","🇦🇱","sq-AL","sq","sq"));
    items.add(new LanguageOption("Amharic","🇪🇹","am-ET","am","am"));
    items.add(new LanguageOption("Arabic","🇸🇦","ar-SA","ar","ar"));
    items.add(new LanguageOption("Armenian","🇦🇲","hy-AM","hy","hy"));
    items.add(new LanguageOption("Azerbaijani","🇦🇿","az-AZ","az","az"));
    items.add(new LanguageOption("Basque","🇪🇸","eu-ES","eu","eu"));
    items.add(new LanguageOption("Belarusian","🇧🇾","be-BY","be","be"));
    items.add(new LanguageOption("Bengali","🇧🇩","bn-BD","bn","bn"));
    items.add(new LanguageOption("Bulgarian","🇧🇬","bg-BG","bg","bg"));
    items.add(new LanguageOption("Burmese","🇲🇲","my-MM","my","my"));
    items.add(new LanguageOption("Catalan","🇪🇸","ca-ES","ca","ca"));
    items.add(new LanguageOption("Croatian","🇭🇷","hr-HR","hr","hr"));
    items.add(new LanguageOption("Czech","🇨🇿","cs-CZ","cs","cs"));
    items.add(new LanguageOption("Danish","🇩🇰","da-DK","da","da"));
    items.add(new LanguageOption("Dutch","🇳🇱","nl-NL","nl","nl"));
    items.add(new LanguageOption("Estonian","🇪🇪","et-EE","et","et"));
    items.add(new LanguageOption("Filipino","🇵🇭","fil-PH","fil","tl"));
    items.add(new LanguageOption("Finnish","🇫🇮","fi-FI","fi","fi"));
    items.add(new LanguageOption("Galician","🇪🇸","gl-ES","gl","gl"));
    items.add(new LanguageOption("Georgian","🇬🇪","ka-GE","ka","ka"));
    items.add(new LanguageOption("Greek","🇬🇷","el-GR","el","el"));
    items.add(new LanguageOption("Gujarati","🇮🇳","gu-IN","gu","gu"));
    items.add(new LanguageOption("Hausa","🇳🇬","ha-NG","ha","ha"));
    items.add(new LanguageOption("Hebrew","🇮🇱","he-IL","he","he"));
    items.add(new LanguageOption("Hungarian","🇭🇺","hu-HU","hu","hu"));
    items.add(new LanguageOption("Icelandic","🇮🇸","is-IS","is","is"));
    items.add(new LanguageOption("Indonesian","🇮🇩","id-ID","id","id"));
    items.add(new LanguageOption("Javanese","🇮🇩","jv-ID","jv","jw"));
    items.add(new LanguageOption("Kannada","🇮🇳","kn-IN","kn","kn"));
    items.add(new LanguageOption("Kazakh","🇰🇿","kk-KZ","kk","kk"));
    items.add(new LanguageOption("Khmer","🇰🇭","km-KH","km","km"));
    items.add(new LanguageOption("Kinyarwanda","🇷🇼","rw-RW","rw",null));
    items.add(new LanguageOption("Lao","🇱🇦","lo-LA","lo","lo"));
    items.add(new LanguageOption("Latvian","🇱🇻","lv-LV","lv","lv"));
    items.add(new LanguageOption("Lithuanian","🇱🇹","lt-LT","lt","lt"));
    items.add(new LanguageOption("Macedonian","🇲🇰","mk-MK","mk","mk"));
    items.add(new LanguageOption("Malay","🇲🇾","ms-MY","ms","ms"));
    items.add(new LanguageOption("Malayalam","🇮🇳","ml-IN","ml","ml"));
    items.add(new LanguageOption("Marathi","🇮🇳","mr-IN","mr","mr"));
    items.add(new LanguageOption("Mongolian","🇲🇳","mn-MN","mn","mn"));
    items.add(new LanguageOption("Nepali","🇳🇵","ne-NP","ne","ne"));
    items.add(new LanguageOption("Norwegian","🇳🇴","nb-NO","nb","no"));
    items.add(new LanguageOption("Persian","🇮🇷","fa-IR","fa","fa"));
    items.add(new LanguageOption("Polish","🇵🇱","pl-PL","pl","pl"));
    items.add(new LanguageOption("Punjabi","🇮🇳","pa-IN","pa","pa"));
    items.add(new LanguageOption("Romanian","🇷🇴","ro-RO","ro","ro"));
    items.add(new LanguageOption("Russian","🇷🇺","ru-RU","ru","ru"));
    items.add(new LanguageOption("Serbian","🇷🇸","sr-RS","sr","sr"));
    items.add(new LanguageOption("Sindhi","🇵🇰","sd-PK","sd","sd"));
    items.add(new LanguageOption("Sinhala","🇱🇰","si-LK","si","si"));
    items.add(new LanguageOption("Slovak","🇸🇰","sk-SK","sk","sk"));
    items.add(new LanguageOption("Slovenian","🇸🇮","sl-SI","sl","sl"));
    items.add(new LanguageOption("Sundanese","🇮🇩","su-ID","su","su"));
    items.add(new LanguageOption("Swahili","🇰🇪","sw-KE","sw","sw"));
    items.add(new LanguageOption("Swedish","🇸🇪","sv-SE","sv","sv"));
    items.add(new LanguageOption("Tamil","🇮🇳","ta-IN","ta","ta"));
    items.add(new LanguageOption("Telugu","🇮🇳","te-IN","te","te"));
    items.add(new LanguageOption("Thai","🇹🇭","th-TH","th","th"));
    items.add(new LanguageOption("Turkish","🇹🇷","tr-TR","tr","tr"));
    items.add(new LanguageOption("Ukrainian","🇺🇦","uk-UA","uk","uk"));
    items.add(new LanguageOption("Urdu","🇵🇰","ur-PK","ur","ur"));
    items.add(new LanguageOption("Uzbek","🇺🇿","uz-UZ","uz","uz"));
    items.add(new LanguageOption("Vietnamese","🇻🇳","vi-VN","vi","vi"));
    items.add(new LanguageOption("Zulu","🇿🇦","zu-ZA","zu",null));
    if(items.size()!=81) throw new IllegalStateException("Expected 81 locale entries");
    LANGUAGES=Collections.unmodifiableList(items);
  }
  private LanguageCatalog(){}
  public static List<LanguageOption> all(){return LANGUAGES;}
  public static String displayNameForRecognizerCode(String code) {
    if (code == null || code.trim().isEmpty()) return "មិនស្គាល់";
    for (LanguageOption option : LANGUAGES) {
      if (code.equals(option.recognizerCode)) return option.name + " (" + code + ")";
    }
    return code;
  }
}
