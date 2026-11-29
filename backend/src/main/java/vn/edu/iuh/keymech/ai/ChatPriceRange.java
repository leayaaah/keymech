package vn.edu.iuh.keymech.ai;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

record ChatPriceRange(BigDecimal min, BigDecimal max, boolean aboveMin, int start, int end) {
    private static final Pattern AMOUNT = Pattern.compile(
        "(?<![\\w.,])(?:(?<whole>\\d+)\\s*tr(?<fraction>\\d{1,3})"
            + "|(?<number>\\d{1,3}(?:[.,]\\d{3})+|\\d+(?:[.,]\\d+)?)(?:\\s*(?<unit>trieu|tr|cu|nghin|ngan|k|vnd|dong|d))?"
            + "(?<half>\\s+ruoi)?)(?![\\w%]|[.,]\\d)");
    private static final Pattern LOWER = Pattern.compile("\\b(tren|hon|tu|it nhat|toi thieu)\\s*$");
    private static final Pattern BETWEEN = Pattern.compile("\\s*(?:den|toi|[-–])\\s*");
    private static final ChatPriceRange EMPTY = new ChatPriceRange(null, null, false, -1, -1);

    static ChatPriceRange parse(String text) {
        var amounts = AMOUNT.matcher(text);
        while (amounts.find()) {
            var amount = Amount.from(amounts);
            var next = AMOUNT.matcher(text).region(amount.end(), text.length());
            if (next.find() && BETWEEN.matcher(text.substring(amount.end(), next.start())).matches()) {
                var last = Amount.from(next);
                BigDecimal min = amount.value(amount.unit() == null ? last.unit() : null);
                BigDecimal max = last.value(last.unit() == null ? amount.unit() : null);
                if (min != null && max != null) {
                    return new ChatPriceRange(min, max, false, amount.start(), last.end());
                }
            }
            BigDecimal value = amount.value(null);
            if (value == null) continue;
            var prefix = LOWER.matcher(text.substring(0, amount.start()));
            if (prefix.find()) {
                boolean strict = "tren".equals(prefix.group(1)) || "hon".equals(prefix.group(1));
                return new ChatPriceRange(value, null, strict, prefix.start(), amount.end());
            }
            return new ChatPriceRange(null, value, false, amount.start(), amount.end());
        }
        return EMPTY;
    }

    // Giá sản phẩm trong MariaDB có đơn vị đồng nguyên.
    BigDecimal inclusiveMinimum() {
        return aboveMin ? min.setScale(0, RoundingMode.FLOOR).add(BigDecimal.ONE) : min;
    }

    boolean matches(BigDecimal price) {
        return (min == null || price.compareTo(inclusiveMinimum()) >= 0) && (max == null || price.compareTo(max) <= 0);
    }

    String removeFrom(String text) {
        return start < 0 ? text : text.substring(0, start) + " " + text.substring(end);
    }

    private record Amount(String number, String unit, boolean grouped, boolean half, int start, int end) {
        static Amount from(Matcher match) {
            String whole = match.group("whole");
            if (whole != null) {
                return new Amount(whole + "." + match.group("fraction"), "tr", false, false, match.start(), match.end());
            }
            String number = match.group("number");
            return new Amount(number, match.group("unit"), number.matches("\\d{1,3}(?:[.,]\\d{3})+"),
                match.group("half") != null, match.start(), match.end());
        }

        BigDecimal value(String inheritedUnit) {
            String effectiveUnit = unit == null ? inheritedUnit : unit;
            if (effectiveUnit == null && !grouped && !number.matches("\\d{4,}")) return null;
            boolean millions = "tr".equals(effectiveUnit) || "trieu".equals(effectiveUnit) || "cu".equals(effectiveUnit);
            boolean thousands = "nghin".equals(effectiveUnit) || "ngan".equals(effectiveUnit) || "k".equals(effectiveUnit);
            boolean abbreviated = millions || thousands;
            String digits = grouped && !abbreviated ? number.replace(".", "").replace(",", "") : number.replace(',', '.');
            if (digits.indexOf('.') != digits.lastIndexOf('.')) return null;
            BigDecimal value = new BigDecimal(digits);
            if (half) value = value.add(new BigDecimal("0.5"));
            if (abbreviated) value = value.multiply(BigDecimal.valueOf(millions ? 1_000_000 : 1_000));
            value = value.stripTrailingZeros();
            return value.precision() - value.scale() <= 18 && value.scale() <= 2
                ? value.setScale(Math.max(0, value.scale())) : null;
        }
    }
}
