package uno.advance_team07.game;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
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
class GameControllerTest {

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private Game game;

  @BeforeEach
  void resetGame() {
    game.reset();
  }

  @Test
  void 認証済みユーザーが参加すると待機部屋の参加者一覧に表示される() throws Exception {
    TestUser user = createUser();

    mockMvc.perform(get("/waiting-room").session(user.session()))
        .andExpect(status().isOk())
        .andExpect(view().name("waiting-room"));

    mockMvc.perform(post("/waiting-room/join").session(user.session()))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/waiting-room"));

    mockMvc.perform(get("/waiting-room").session(user.session()))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString(user.username())));
  }

  @Test
  void 参加者が3人なら開始後に全員が対戦画面を開ける() throws Exception {
    List<TestUser> users = joinUsers(3);

    mockMvc.perform(post("/game/start").session(users.get(0).session()))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/game"));

    for (TestUser user : users) {
      mockMvc.perform(get("/game").session(user.session()))
          .andExpect(status().isOk())
          .andExpect(view().name("waiting-room"))
          .andExpect(content().string(containsString("テキサスホールデム対戦")));
    }
  }

  @Test
  void 参加者が4人でも対戦を開始できる() throws Exception {
    List<TestUser> users = joinUsers(4);

    mockMvc.perform(post("/game/start").session(users.get(0).session()))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/game"));

    for (TestUser user : users) {
      mockMvc.perform(get("/game").session(user.session()))
          .andExpect(status().isOk())
          .andExpect(content().string(containsString("テキサスホールデム対戦")));
    }
  }

  @Test
  void 参加者が2人なら開始せず必要人数を表示する() throws Exception {
    List<TestUser> users = joinUsers(2);

    MvcResult startResult = mockMvc.perform(post("/game/start").session(users.get(0).session()))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/waiting-room"))
        .andExpect(flash().attributeExists("message"))
        .andReturn();

    mockMvc.perform(get("/waiting-room")
        .session(users.get(0).session())
        .flashAttrs(startResult.getFlashMap()))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("3人以上必要です（現在2人）")));
  }

  @Test
  void 参加者が5人なら開始せず上限を表示する() throws Exception {
    List<TestUser> users = joinUsers(5);

    MvcResult startResult = mockMvc.perform(post("/game/start").session(users.get(0).session()))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/waiting-room"))
        .andExpect(flash().attributeExists("message"))
        .andReturn();

    mockMvc.perform(get("/waiting-room")
        .session(users.get(0).session())
        .flashAttrs(startResult.getFlashMap()))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("参加上限は4人です（現在5人）")));
  }

  @Test
  void 認証済みでも参加していないユーザーは対戦画面へ入れない() throws Exception {
    List<TestUser> participants = joinUsers(3);
    TestUser nonParticipant = createUser();
    mockMvc.perform(post("/game/start").session(participants.get(0).session()))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/game"));

    mockMvc.perform(get("/game").session(nonParticipant.session()))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/waiting-room"));
  }

  @Test
  void 未認証ユーザーは待機部屋へ入れない() throws Exception {
    mockMvc.perform(get("/waiting-room"))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/login"));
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
    String username = "game-user-" + UUID.randomUUID();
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