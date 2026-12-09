package com.dineaura.service;

import com.dineaura.dto.response.MenuItemView;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Goi y mon cho khach (trang "AI menu concierge" cua customer-fe).
 *
 * <p>Backend Express cu goi mot LLM ben ngoai; ban nay khong phu thuoc dich vu ngoai ma xep hang mon dang ban hom
 * nay (con hang, khong bi an) theo tu khoa khach nhap (ghi chu / cau hoi tiep theo), tuan theo che do an trong lua
 * chon (chay, khong hai san, khong con) va so mon khach muon ("Suggest N dishes"). Khong co tu khoa khop thi tra mon
 * dau thuc don de trang khong bao gio bi trong khi thuc don con mon.
 */
@Service
@RequiredArgsConstructor
public class CustomerAiService {
    static final int DEFAULT_COUNT = 3;
    static final int MAX_COUNT = 8;

    private static final Pattern COUNT = Pattern.compile("suggest\\s+(\\d{1,2})\\s+dish", Pattern.CASE_INSENSITIVE);
    private static final Pattern NOTE = Pattern.compile(
            "additional note from the guest:\\s*(.+?)\\.(?:\\s|$)", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern DIETARY = Pattern.compile(
            "dietary preference is\\s*(.+?)\\.(?:\\s|$)", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final String FOLLOW_UP = "guest follow-up:";

    /** Tu ngu phap / khung cau lenh cua frontend: khong mang y nghia chon mon (da bo dau, chu thuong). */
    private static final Set<String> STOP_WORDS = Set.of(
            "the", "and", "for", "with", "some", "any", "want", "wants", "like", "please", "give", "show", "tell",
            "me", "my", "we", "you", "your", "our", "can", "could", "would", "should", "need", "have", "has", "that",
            "this", "what", "which", "something", "anything", "dish", "dishes", "food", "foods", "menu", "eat",
            "guest", "guests", "table", "today", "more", "less", "other", "another", "else", "not", "too", "very",
            "toi", "minh", "muon", "cho", "mon", "an", "va", "co", "khong", "la", "mot", "nhung", "cac",
            "nao", "hon", "them", "nua", "giup", "voi", "thi", "duoc", "hay", "goi", "gi");

    private static final Set<String> VEGETARIAN_WORDS = Set.of("vegetarian", "vegan", "veggie", "chay");
    private static final List<String> SEAFOOD_WORDS = List.of("seafood", "hai san", "shrimp", "prawn", "crab", "squid",
            "fish", "salmon", "tuna", "oyster", "lobster", "clam", "mussel", "scallop", "tom ", "cua ", "muc ",
            "ngheu", "so diep", "hau ", "ca hoi", "ca ngu", "ghe ");
    private static final List<String> ALCOHOL_WORDS = List.of("alcohol", "beer", "wine", "cocktail", "whisky",
            "whiskey", "vodka", "sake", "soju", "liquor", "champagne", "bia ", "ruou", "ruou vang");

    private final CustomerGuard guard;
    private final CustomerMenuService menuService;

    public record Suggestion(String message, List<MenuItemView> items) {
    }

    public Suggestion suggest(String restaurantId, String branchId, String prompt) {
        guard.activeBranchOf(restaurantId, branchId);
        String text = prompt == null ? "" : prompt;
        boolean vi = normalize(text).contains("tieng viet");

        Intent intent = Intent.parse(text);
        List<MenuItemView> available = menuService
                .branchMenu(restaurantId, branchId, true, CustomerMenuService.Filter.NONE).stream()
                .filter(i -> !i.isSoldOut())
                .filter(i -> !intent.vegetarianOnly || i.isVegetarian())
                .filter(i -> !intent.noSeafood || !mentions(i, SEAFOOD_WORDS))
                .filter(i -> !intent.noAlcohol || !mentions(i, ALCOHOL_WORDS))
                .toList();
        if (available.isEmpty()) {
            return new Suggestion(vi
                    ? "Hiện chưa có món nào phù hợp trong thực đơn hôm nay."
                    : "There are no matching dishes on today's menu right now.", List.of());
        }

        List<MenuItemView> picked = new ArrayList<>();
        if (!intent.keywords.isEmpty()) {
            available.stream()
                    .map(i -> new Scored(i, score(i, intent.keywords)))
                    .filter(s -> s.score > 0)
                    .sorted(Comparator.comparingInt((Scored s) -> s.score).reversed())
                    .limit(intent.count)
                    .forEach(s -> picked.add(s.item));
        }
        boolean matched = !picked.isEmpty();
        if (!matched) {
            available.stream().limit(intent.count).forEach(picked::add);
        }
        return new Suggestion(message(picked, matched, vi), picked);
    }

    private static String message(List<MenuItemView> items, boolean matched, boolean vi) {
        StringBuilder sb = new StringBuilder();
        if (matched) {
            sb.append(vi ? "Đây là các món trong thực đơn hôm nay phù hợp với lựa chọn của bạn:"
                    : "Here are dishes from today's menu that fit your choices:");
        } else {
            sb.append(vi ? "Mình chưa tìm thấy món khớp chính xác, đây là vài món nổi bật trong thực đơn hôm nay:"
                    : "I couldn't find an exact match, so here are some picks from today's menu:");
        }
        for (int i = 0; i < items.size(); i++) {
            MenuItemView item = items.get(i);
            sb.append('\n').append(i + 1).append(". ").append(item.name());
            if (item.description() != null && !item.description().isBlank()) {
                sb.append(" – ").append(item.description().trim());
            }
        }
        return sb.toString();
    }

    private static int score(MenuItemView item, Set<String> keywords) {
        String name = normalize(item.name());
        String desc = normalize(item.description());
        String category = item.category() == null ? "" : normalize(item.category().name());
        String tags = normalize(String.join(" ", item.tags() == null ? List.of() : item.tags()));
        String ingredients = normalize(String.join(" ", item.ingredients() == null ? List.of() : item.ingredients()));
        int score = 0;
        for (String k : keywords) {
            if (name.contains(k)) score += 3;
            if (tags.contains(k)) score += 2;
            if (ingredients.contains(k)) score += 2;
            if (category.contains(k)) score += 2;
            if (desc.contains(k)) score += 1;
            if (VEGETARIAN_WORDS.contains(k) && item.isVegetarian()) score += 2;
        }
        return score;
    }

    private static boolean mentions(MenuItemView item, List<String> words) {
        // Them dau cach cuoi de cac tu ngan ("tom ", "bia ") khong khop nham giua tu khac.
        String haystack = normalize(item.name() + " " + (item.category() == null ? "" : item.category().name()) + " "
                + String.join(" ", item.tags() == null ? List.of() : item.tags()) + " "
                + String.join(" ", item.ingredients() == null ? List.of() : item.ingredients())) + " ";
        return words.stream().anyMatch(haystack::contains);
    }

    /** Bo dau tieng Viet, chu thuong: "Gà nướng" -> "ga nuong". */
    static String normalize(String s) {
        if (s == null) return "";
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}+", "")
                .replace('đ', 'd').replace('Đ', 'D').toLowerCase(Locale.ROOT);
    }

    private record Scored(MenuItemView item, int score) {
    }

    /** Y dinh rut ra tu doan prompt frontend ghep (khung cau co dinh + ghi chu / cau hoi tiep theo cua khach). */
    private static final class Intent {
        int count = DEFAULT_COUNT;
        boolean vegetarianOnly;
        boolean noSeafood;
        boolean noAlcohol;
        Set<String> keywords = Set.of();

        static Intent parse(String prompt) {
            Intent intent = new Intent();
            Matcher count = COUNT.matcher(prompt);
            if (count.find()) {
                intent.count = Math.max(1, Math.min(MAX_COUNT, Integer.parseInt(count.group(1))));
            }

            Matcher dietary = DIETARY.matcher(prompt);
            if (dietary.find()) {
                String d = normalize(dietary.group(1));
                intent.vegetarianOnly = VEGETARIAN_WORDS.stream().anyMatch(d::contains) || d.contains("mon chay");
                boolean negated = d.startsWith("no ") || d.startsWith("khong ");
                intent.noSeafood = negated && (d.contains("seafood") || d.contains("hai san"));
                intent.noAlcohol = negated && (d.contains("alcohol") || d.contains("con"));
            }

            // Tu khoa chi lay tu phan do KHACH viet (ghi chu + cau hoi tiep theo), khong lay khung cau co dinh
            // hay lich su tro chuyen (se day lai chinh cac mon da goi y).
            StringBuilder guestText = new StringBuilder();
            Matcher note = NOTE.matcher(prompt);
            if (note.find()) guestText.append(note.group(1)).append(' ');
            String lower = prompt.toLowerCase(Locale.ROOT);
            int fu = lower.lastIndexOf(FOLLOW_UP);
            if (fu >= 0) {
                String rest = prompt.substring(fu + FOLLOW_UP.length());
                int end = rest.indexOf("\n\n");
                guestText.append(end >= 0 ? rest.substring(0, end) : rest);
            } else if (guestText.isEmpty() && !lower.contains("suggest ") && !lower.contains("dietary preference")) {
                guestText.append(prompt); // prompt tu do (khong phai khung cua frontend)
            }

            Set<String> keywords = new LinkedHashSet<>();
            for (String token : normalize(guestText.toString()).split("[^a-z0-9]+")) {
                if (token.length() >= 2 && !STOP_WORDS.contains(token)) keywords.add(token);
            }
            intent.keywords = keywords;
            // Khach tu noi "chay / vegetarian" trong cau hoi cung duoc tinh la chi lay mon chay.
            if (keywords.stream().anyMatch(VEGETARIAN_WORDS::contains)) intent.vegetarianOnly = true;
            return intent;
        }
    }
}
