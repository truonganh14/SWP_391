package com.dineaura.service;

import com.dineaura.dto.response.MenuItemView;
import com.dineaura.exception.ApiException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CustomerAiServiceTest {
    static final String R = "r1";
    static final String B = "b1";

    @Mock CustomerGuard guard;
    @Mock CustomerMenuService menuService;

    CustomerAiService service;

    @BeforeEach
    void setUp() {
        service = new CustomerAiService(guard, menuService);
        when(menuService.branchMenu(eq(R), eq(B), anyBoolean(), any())).thenReturn(List.of(
                item("m1", "Bún bò Huế", "Nước dùng đậm đà", "Món nước", List.of("cay"), List.of("bò", "sả"),
                        false, false),
                item("m2", "Gỏi cuốn tôm", "Cuốn tươi mát", "Khai vị", List.of("nhẹ"), List.of("tôm", "bún"),
                        false, false),
                item("m3", "Đậu hũ sốt cà", "Món chay thanh đạm", "Món chay", List.of("chay"), List.of("đậu hũ"),
                        true, false),
                item("m4", "Bia Saigon", "Bia lạnh", "Đồ uống", List.of(), List.of(), true, false),
                item("m5", "Cơm gà xối mỡ", "Gà giòn", "Cơm", List.of(), List.of("gà"), false, true)));   // het hang
    }

    private static MenuItemView item(String id, String name, String desc, String category, List<String> tags,
                                     List<String> ingredients, boolean vegetarian, boolean soldOut) {
        return new MenuItemView(id, R, name, desc, List.of(), tags, ingredients, vegetarian, 50_000d, 50_000d, 10d,
                new MenuItemView.CategoryRef("c-" + category, category), null, false, soldOut, null, null);
    }

    private static List<String> names(CustomerAiService.Suggestion s) {
        return s.items().stream().map(MenuItemView::name).toList();
    }

    @Test
    void ranksByTheGuestsNoteIgnoringDiacriticsAndSkipsSoldOutItems() {
        var s = service.suggest(R, B, "Suggest 3 dishes for 2 guests. Dietary preference is No preference. "
                + "Additional note from the guest: muốn món cay với bo. Return dishes that fit.");

        assertThat(names(s)).containsExactly("Bún bò Huế");   // "bo" khop "bò" sau khi bo dau; khong co mon het hang
        assertThat(s.message()).contains("1. Bún bò Huế");
    }

    @Test
    void followUpUsesOnlyTheLatestGuestMessageNotTheChatHistory() {
        String prompt = "Suggest 3 dishes for 2 guests. Dietary preference is No preference. No additional note "
                + "from the guest.\n\nContinue this menu recommendation conversation.\n\n"
                + "Conversation so far:\nAI: 1. Bún bò Huế\nGuest: hello\n\n"
                + "Guest follow-up: something with tôm\n\nAnswer conversationally.";

        var s = service.suggest(R, B, prompt);

        assertThat(names(s)).containsExactly("Gỏi cuốn tôm");
    }

    @Test
    void vegetarianDietaryChoiceKeepsOnlyVegetarianDishes() {
        var s = service.suggest(R, B, "Suggest 5 dishes for 1 guest. Dietary preference is Vegetarian. "
                + "No additional note from the guest.");

        assertThat(names(s)).containsExactlyInAnyOrder("Đậu hũ sốt cà", "Bia Saigon");
    }

    @Test
    void noSeafoodAndNoAlcoholChoicesExcludeThoseDishes() {
        var noSeafood = service.suggest(R, B, "Suggest 8 dishes for 1 guest. Dietary preference is No seafood. "
                + "No additional note from the guest.");
        assertThat(names(noSeafood)).doesNotContain("Gỏi cuốn tôm").contains("Bún bò Huế");

        var noAlcohol = service.suggest(R, B, "Suggest 8 dishes for 1 guest. Dietary preference is Không cồn. "
                + "No additional note from the guest.");
        assertThat(names(noAlcohol)).doesNotContain("Bia Saigon").contains("Bún bò Huế");
    }

    @Test
    void withoutAnyKeywordMatchItFallsBackToTheFirstDishesOfTheMenuUpToTheRequestedCount() {
        var s = service.suggest(R, B, "Suggest 2 dishes for 2 guests. Dietary preference is No preference. "
                + "Additional note from the guest: xyzabc.");

        assertThat(names(s)).containsExactly("Bún bò Huế", "Gỏi cuốn tôm");
        assertThat(s.message()).contains("couldn't find an exact match");
    }

    @Test
    void countIsCappedAndDefaultsToThree() {
        assertThat(service.suggest(R, B, "Suggest 99 dishes for 1 guest.").items()).hasSize(4);   // menu chi con 4 mon
        assertThat(service.suggest(R, B, "").items()).hasSize(3);
        assertThat(service.suggest(R, B, null).items()).hasSize(3);
    }

    @Test
    void answersInVietnameseWhenTheFrontendAsksForIt() {
        var s = service.suggest(R, B, "Suggest 2 dishes for 1 guest. Hãy trả lời bằng tiếng Việt.");

        assertThat(s.message()).startsWith("Mình chưa tìm thấy");
    }

    @Test
    void emptyMenuReturnsAnEmptyListInsteadOfFailing() {
        when(menuService.branchMenu(eq(R), eq(B), anyBoolean(), any())).thenReturn(List.of());

        var s = service.suggest(R, B, "Suggest 3 dishes");

        assertThat(s.items()).isEmpty();
        assertThat(s.message()).isNotBlank();
    }

    @Test
    void inactiveOrForeignBranchIsRejectedByTheGuard() {
        when(guard.activeBranchOf(R, "other")).thenThrow(ApiException.notFound("BRANCH_NOT_FOUND", "Branch not found!"));

        assertThatThrownBy(() -> service.suggest(R, "other", "hi")).isInstanceOf(ApiException.class);
    }
}
