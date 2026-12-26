package com.kula.dubbing;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** The exact 81 source locale choices inspected in the DubMog 2.3.13 client. */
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
    items.add(new LanguageOption("French (CA)","🇨🇦","fr-CA","fr",null));
    items.add(new LanguageOption("French (FR)","🇫🇷","fr-FR","fr",null));
    items.add(new LanguageOption("German","🇩🇪","de-DE","de",null));
    items.add(new LanguageOption("Hindi","🇮🇳","hi-IN","hi",null));
    items.add(new LanguageOption("Italian","🇮🇹","it-IT","it",null));
    items.add(new LanguageOption("Japanese","🇯🇵","ja-JP","ja","ja"));
    items.add(new LanguageOption("Korean","🇰🇷","ko-KR","ko","ko"));
    items.add(new LanguageOption("Portuguese (BR)","🇧🇷","pt-BR","pt",null));
    items.add(new LanguageOption("Spanish (ES)","🇪🇸","es-ES","es",null));
    items.add(new LanguageOption("Spanish (US)","🇲🇽","es-US","es",null));
    items.add(new LanguageOption("Afrikaans","🇿🇦","af-ZA","af",null));
    items.add(new LanguageOption("Akan (Twi)","🇬🇭","ak-GH","ak",null));
    items.add(new LanguageOption("Albanian","🇦🇱","sq-AL","sq",null));
    items.add(new LanguageOption("Amharic","🇪🇹","am-ET","am",null));
    items.add(new LanguageOption("Arabic","🇸🇦","ar-SA","ar",null));
    items.add(new LanguageOption("Armenian","🇦🇲","hy-AM","hy",null));
    items.add(new LanguageOption("Azerbaijani","🇦🇿","az-AZ","az",null));
    items.add(new LanguageOption("Basque","🇪🇸","eu-ES","eu",null));
    items.add(new LanguageOption("Belarusian","🇧🇾","be-BY","be",null));
    items.add(new LanguageOption("Bengali","🇧🇩","bn-BD","bn",null));
    items.add(new LanguageOption("Bulgarian","🇧🇬","bg-BG","bg",null));
    items.add(new LanguageOption("Burmese","🇲🇲","my-MM","my",null));
    items.add(new LanguageOption("Catalan","🇪🇸","ca-ES","ca",null));
    items.add(new LanguageOption("Croatian","🇭🇷","hr-HR","hr",null));
    items.add(new LanguageOption("Czech","🇨🇿","cs-CZ","cs",null));
    items.add(new LanguageOption("Danish","🇩🇰","da-DK","da",null));
    items.add(new LanguageOption("Dutch","🇳🇱","nl-NL","nl",null));
    items.add(new LanguageOption("Estonian","🇪🇪","et-EE","et",null));
    items.add(new LanguageOption("Filipino","🇵🇭","fil-PH","fil",null));
    items.add(new LanguageOption("Finnish","🇫🇮","fi-FI","fi",null));
    items.add(new LanguageOption("Galician","🇪🇸","gl-ES","gl",null));
    items.add(new LanguageOption("Georgian","🇬🇪","ka-GE","ka",null));
    items.add(new LanguageOption("Greek","🇬🇷","el-GR","el",null));
    items.add(new LanguageOption("Gujarati","🇮🇳","gu-IN","gu",null));
    items.add(new LanguageOption("Hausa","🇳🇬","ha-NG","ha",null));
    items.add(new LanguageOption("Hebrew","🇮🇱","he-IL","he",null));
    items.add(new LanguageOption("Hungarian","🇭🇺","hu-HU","hu",null));
    items.add(new LanguageOption("Icelandic","🇮🇸","is-IS","is",null));
    items.add(new LanguageOption("Indonesian","🇮🇩","id-ID","id",null));
    items.add(new LanguageOption("Javanese","🇮🇩","jv-ID","jv",null));
    items.add(new LanguageOption("Kannada","🇮🇳","kn-IN","kn",null));
    items.add(new LanguageOption("Kazakh","🇰🇿","kk-KZ","kk",null));
    items.add(new LanguageOption("Khmer","🇰🇭","km-KH","km","km"));
    items.add(new LanguageOption("Kinyarwanda","🇷🇼","rw-RW","rw",null));
    items.add(new LanguageOption("Lao","🇱🇦","lo-LA","lo","lo"));
    items.add(new LanguageOption("Latvian","🇱🇻","lv-LV","lv",null));
    items.add(new LanguageOption("Lithuanian","🇱🇹","lt-LT","lt",null));
    items.add(new LanguageOption("Macedonian","🇲🇰","mk-MK","mk",null));
    items.add(new LanguageOption("Malay","🇲🇾","ms-MY","ms",null));
    items.add(new LanguageOption("Malayalam","🇮🇳","ml-IN","ml",null));
    items.add(new LanguageOption("Marathi","🇮🇳","mr-IN","mr",null));
    items.add(new LanguageOption("Mongolian","🇲🇳","mn-MN","mn",null));
    items.add(new LanguageOption("Nepali","🇳🇵","ne-NP","ne",null));
    items.add(new LanguageOption("Norwegian","🇳🇴","nb-NO","nb",null));
    items.add(new LanguageOption("Persian","🇮🇷","fa-IR","fa",null));
    items.add(new LanguageOption("Polish","🇵🇱","pl-PL","pl",null));
    items.add(new LanguageOption("Punjabi","🇮🇳","pa-IN","pa",null));
    items.add(new LanguageOption("Romanian","🇷🇴","ro-RO","ro",null));
    items.add(new LanguageOption("Russian","🇷🇺","ru-RU","ru",null));
    items.add(new LanguageOption("Serbian","🇷🇸","sr-RS","sr",null));
    items.add(new LanguageOption("Sindhi","🇵🇰","sd-PK","sd",null));
    items.add(new LanguageOption("Sinhala","🇱🇰","si-LK","si",null));
    items.add(new LanguageOption("Slovak","🇸🇰","sk-SK","sk",null));
    items.add(new LanguageOption("Slovenian","🇸🇮","sl-SI","sl",null));
    items.add(new LanguageOption("Sundanese","🇮🇩","su-ID","su",null));
    items.add(new LanguageOption("Swahili","🇰🇪","sw-KE","sw",null));
    items.add(new LanguageOption("Swedish","🇸🇪","sv-SE","sv",null));
    items.add(new LanguageOption("Tamil","🇮🇳","ta-IN","ta",null));
    items.add(new LanguageOption("Telugu","🇮🇳","te-IN","te",null));
    items.add(new LanguageOption("Thai","🇹🇭","th-TH","th","th"));
    items.add(new LanguageOption("Turkish","🇹🇷","tr-TR","tr",null));
    items.add(new LanguageOption("Ukrainian","🇺🇦","uk-UA","uk",null));
    items.add(new LanguageOption("Urdu","🇵🇰","ur-PK","ur",null));
    items.add(new LanguageOption("Uzbek","🇺🇿","uz-UZ","uz",null));
    items.add(new LanguageOption("Vietnamese","🇻🇳","vi-VN","vi",null));
    items.add(new LanguageOption("Zulu","🇿🇦","zu-ZA","zu",null));
    if(items.size()!=81) throw new IllegalStateException("Expected 81 locale entries");
    LANGUAGES=Collections.unmodifiableList(items);
  }
  private LanguageCatalog(){}
  public static List<LanguageOption> all(){return LANGUAGES;}
}
