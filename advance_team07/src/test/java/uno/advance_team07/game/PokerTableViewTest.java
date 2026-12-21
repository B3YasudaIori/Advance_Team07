package uno.advance_team07.game;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
class PokerTableViewTest {

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private Game game;

  @BeforeEach
  void resetGame() {
    game.reset();
  }

  @Test
  void pokerTableDisplaysCardsAndBetActions() throws Exception {
    List<TestUser> users = joinUsers(3);

    mockMvc.perform(post("/game/start")
        .session(users.get(0).session())
        .param("startingBet", "5"))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/game"));

    mockMvc.perform(get("/game").session(users.get(0).session()))
        .andExpect(status().isOk())
        .andExpect(view().name("poker-table"))
        .andExpect(content().string(containsString("共有カード")))
        .andExpect(content().string(containsString("現在のベット")))
        .andExpect(content().string(containsString("チェック")))
        .andExpect(content().string(containsString("コール")))
        .andExpect(content().string(containsString("フォールド")))
        .andExpect(content().string(containsString("追加ベット")));

    mockMvc.perform(get("/game/state").session(users.get(0).session()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.pot").value(15))
        .andExpect(jsonPath("$.currentBet").value(0))
        .andExpect(jsonPath("$.players.length()").value(3))
        .andExpect(jsonPath("$.players[0].cards.length()").value(2));
  }

  @Test
  void actionResultAndCurrentBetAreShownToParticipants() throws Exception {
    List<TestUser> users = joinUsers(3);

    mockMvc.perform(post("/game/start")
        .session(users.get(0).session())
        .param("startingBet", "5"))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/game"));

    mockMvc.perform(post("/game/action")
        .session(users.get(0).session())
        .param("action", "RAISE")
        .param("amount", "3"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.pot").value(18))
        .andExpect(jsonPath("$.currentBet").value(3))
        .andExpect(jsonPath("$.players[0].lastAction").value("追加ベット 3"))
        .andExpect(jsonPath("$.players[0].totalBet").value(8));

    mockMvc.perform(get("/game/state").session(users.get(1).session()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.pot").value(18))
        .andExpect(jsonPath("$.currentBet").value(3))
        .andExpect(jsonPath("$.players[0].lastAction").value("追加ベット 3"));
  }

  @Test
  void waitingRoomRedirectsBeforeGameStarts() throws Exception {
    List<TestUser> users = joinUsers(3);

    mockMvc.perform(get("/game").session(users.get(0).session()))
        .andExpect(status().isOk())
        .andExpect(view().name("poker-table"))
        .andExpect(content().string(containsString("href=\"/waiting-room\"")))
        .andExpect(content().string(containsString("待機部屋へ戻る")));
  }

  @Test
  void noActionLinksAreShownToSpectators() throws Exception {
    List<TestUser> users = joinUsers(3);
    TestUser spectator = createUser();

    mockMvc.perform(post("/game/start")
        .session(users.get(0).session())
        .param("startingBet", "5"))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/game"));

    mockMvc.perform(get("/game").session(spectator.session()))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/waiting-room"));
  }

  @Test
  void 対戦開始前は待機部屋へ戻れる導線を表示し開始後は表示しない() throws Exception {
    List<TestUser> users = joinUsers(3);

    mockMvc.perform(get("/game").session(users.get(0).session()))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("href=\"/waiting-room\"")))
        .andExpect(content().string(containsString("待機部屋へ戻る")));

    mockMvc.perform(post("/game/start")
        .session(users.get(0).session())
        .param("startingBet", "5"))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/game"));

    mockMvc.perform(get("/game").session(users.get(0).session()))
        .andExpect(status().isOk())
        .andExpect(content().string(not(containsString("待機部屋へ戻る"))));
  }

  private List<TestUser> joinUsers(int count) throws Exception {
    List<TestUser> users = new ArrayList<>();
    for (int i = 0; i < count; i++) {
      TestUser user = createUser();
      users.add(user);
      mockMvc.perform(post("/waiting-room/join").session(user.session()))
          .andExpect(status().is3xxRedirection())
          .andExpect(redirectedUrl("/waiting-room"));
    }
    return users;
  }

  private TestUser createUser() throws Exception {
    String username = "poker-view-" + UUID.randomUUID();
    mockMvc.perform(post("/register")
        .param("username", username)
        .param("password", "password"))
        .andExpect(status().isOk());

    MvcResult loginResult = mockMvc.perform(post("/login")
        .param("username", username)
        .param("password", "password"))
        .andExpect(status().isOk())
        .andReturn();
    MockHttpSession session = (MockHttpSession) loginResult.getRequest().getSession(false);
    assertNotNull(session, "ログイン後の認証状態がセッションに保存されること");
    return new TestUser(username, session);
  }

  private record TestUser(String username, MockHttpSession session) {
  }
}
