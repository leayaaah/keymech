package vn.edu.iuh.keymech.ai;

import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

final class ChatQueryText {
    private static final Set<String> KEYBOARD_WORDS = words("""
        phim keyboard switch linear tactile clicky red brown blue black yellow silver
        hot swap keycap oem pbt abs profile ansi iso stem
        layout fullsize tkl 100% 80% 75% 65% 60% 40% custom kit barebone plate pcb stabilizer
        gaming game led rgb wireless bluetooth usb silent solder lube puller
        quang optical hall effect magnetic rapid trigger membrane 96% nkro polling firmware
        remap macro telex vni housing actuation travel gasket thock clack ping
        pho bien chay noi bat web shop
        """);
    private static final Set<String> STOP_WORDS = words("""
        a ban co khong nao gi the duoi tren toi tam khoang trieu tr nghin k dong vnd
        tu van nen chon goi y phu hop dung cho can thich loai khac nhau so sanh voi va hoac
        con hang het tim mua gia re dat cu ngan sach san pham cai gom mot bo mau day cap
        duoc roi nua minh nay do ay la may du se sao
        """);
    private static final Set<String> FILLER = words("oi nhe giup xin nho cam on ok okay um uh ha nha vay");
    private static final Pattern CATALOG_PHRASE = Pattern.compile(
        "\\b(?:ban phim|phu kien|ke tay|cap usb(?:[ -]c)?|cap sac|dung cu|go em|it on|am thanh|van phong"
            + "|hoc tap|khong day|mach han|quang co|quang hoc|co hoc|tu tinh|hall effect|rapid trigger|ve sinh|bao duong|luc nhan"
            + "|hanh trinh|diem kich hoat|tieu am|go dup|tieng viet|pho bien|ban chay|noi bat)\\b");

    private static final Pattern PRODUCT_PREFERENCES = Pattern.compile(
        "\\b(?:gaming|game|lap trinh|hoc tap|van phong|khong day|wireless|bluetooth|rgb|go em|it on|silent)\\b");

    private ChatQueryText() {}

    static boolean hasProductPreferences(String text) {
        return PRODUCT_PREFERENCES.matcher(text).find();
    }

    // Chỉ dùng cụm tư vấn đã soạn và từ danh mục công khai. Chỉ cụm tư vấn được gửi vào prompt.
    static String catalogQuery(String question, Set<String> catalogTerms) {
        var phrases = CATALOG_PHRASE.matcher(question).results().map(match -> match.group());
        var tokens = ChatCatalog.WORD.matcher(question).results().map(match -> match.group())
            .filter(token -> !STOP_WORDS.contains(token) && !FILLER.contains(token))
            .filter(token -> KEYBOARD_WORDS.contains(token) || catalogTerms.contains(token));
        return Stream.concat(phrases, tokens).distinct().collect(Collectors.joining(" "));
    }

    private static Set<String> words(String text) {
        return Set.of(text.strip().split("\\s+"));
    }

}
