package uno.advance_team07.game;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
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
import org.springframework.core.env.Environment;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import uno.advance_team07.player.PlayerMapper;

@SpringBootTest
@AutoConfigureMockMvc
class GameControllerTest {

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private Game game;

  @Autowired
  private GameMapper gameMapper;

  @Autowired
  private PlayerMapper playerMapper;

  @Autowired
  private Environment environment;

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
    assertThat(gameMapper.findParticipants(1)).contains(user.username());
  }

  @Test
  void snapshotRevisionはゲーム状態の変更ごとに増加する() throws Exception {
    Game.Snapshot initial = game.snapshot();
    List<TestUser> users = List.of(createUser(), createUser(), createUser());

    assertThat(game.join(users.get(0).username())).isEqualTo(Game.JoinResult.JOINED);
    Game.Snapshot afterFirstJoin = game.snapshot();
    assertThat(afterFirstJoin.revision()).isGreaterThan(initial.revision());
    assertThat(afterFirstJoin.participants()).containsExactly(users.get(0).username());

    assertThat(game.join(users.get(1).username())).isEqualTo(Game.JoinResult.JOINED);
    assertThat(game.join(users.get(2).username())).isEqualTo(Game.JoinResult.JOINED);
    long beforeStart = game.snapshot().revision();
    assertThat(game.start()).isEqualTo(Game.StartResult.STARTED);

    Game.Snapshot afterStart = game.snapshot();
    assertThat(afterStart.revision()).isGreaterThan(beforeStart);
    assertThat(afterStart.started()).isTrue();
  }

  @Test
  void 参加者が4人いると5人目はDBに保存されず上限エラーを表示する() throws Exception {
    joinUsers(4);
    TestUser fifthUser = createUser();

    MvcResult joinResult = mockMvc.perform(post("/waiting-room/join").session(fifthUser.session()))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/waiting-room"))
        .andExpect(flash().attributeExists("message"))
        .andReturn();

    mockMvc.perform(get("/waiting-room")
        .session(fifthUser.session())
        .flashAttrs(joinResult.getFlashMap()))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("参加上限は4人です")));
    assertThat(gameMapper.findParticipants(1)).hasSize(4).doesNotContain(fifthUser.username());
  }

  @Test
  void 待機中の参加者は退出するとDBから削除される() throws Exception {
    TestUser user = createUser();
    mockMvc.perform(post("/waiting-room/join").session(user.session()));

    mockMvc.perform(get("/waiting-room").session(user.session()))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("action=\"/waiting-room/leave\"")))
        .andExpect(content().string(containsString(">退出</button>")));

    mockMvc.perform(post("/waiting-room/leave").session(user.session()))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/waiting-room"));

    assertThat(gameMapper.findParticipants(1)).doesNotContain(user.username());
  }

  @Test
  void HTTPポートは80に設定される() {
    assertThat(environment.getProperty("server.port")).isEqualTo("80");
  }

  @Test
  void 同じユーザーが2回参加しても一覧に重複登録されない() throws Exception {
    TestUser user = createUser();

    mockMvc.perform(post("/waiting-room/join").session(user.session()))
        .andExpect(status().is3xxRedirection());
    mockMvc.perform(post("/waiting-room/join").session(user.session()))
        .andExpect(status().is3xxRedirection());

    assertThat(gameMapper.findParticipants(1)).containsExactly(user.username());
  }

  @Test
  void 対戦開始後の参加と退出を拒否する() throws Exception {
    List<TestUser> participants = joinUsers(3);
    TestUser outsider = createUser();
    mockMvc.perform(post("/game/start").session(participants.get(0).session()))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/game"));

    mockMvc.perform(post("/waiting-room/join").session(outsider.session()))
        .andExpect(status().is3xxRedirection())
        .andExpect(flash().attribute("message", "対戦が開始済みのため参加できません。"));
    mockMvc.perform(post("/waiting-room/leave").session(participants.get(0).session()))
        .andExpect(status().is3xxRedirection())
        .andExpect(flash().attribute("message", "参加状態を解除できませんでした。"));

    assertThat(gameMapper.findParticipants(1))
        .containsExactlyElementsOf(participants.stream().map(TestUser::username).toList());
  }

  @Test
  void 参加していないユーザーは対戦を開始できない() throws Exception {
    TestUser nonParticipant = createUser();

    mockMvc.perform(post("/game/start").session(nonParticipant.session()))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/waiting-room"))
        .andExpect(flash().attribute("message", "参加者のみ対戦を開始できます。"));

    assertThat(gameMapper.isStarted(1)).isFalse();
  }

  @Test
  void 未認証ユーザーは参加退出対戦開始を実行できない() throws Exception {
    mockMvc.perform(post("/waiting-room/join"))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/login"));
    mockMvc.perform(post("/waiting-room/leave"))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/login"));
    mockMvc.perform(post("/game/start"))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/login"));

    assertThat(gameMapper.findParticipants(1)).isEmpty();
    assertThat(gameMapper.isStarted(1)).isFalse();
  }

  @Test
  void 参加者が3人なら開始後に全員が対戦画面を開ける() throws Exception {
    List<TestUser> users = joinUsers(3);

    mockMvc.perform(post("/game/start").session(users.get(0).session()))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/game"));
    assertThat(gameMapper.isStarted(1)).isTrue();

    for (TestUser user : users) {
      mockMvc.perform(get("/game").session(user.session()))
          .andExpect(status().isOk())
          .andExpect(view().name("poker-table"))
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
  void 掛け金が5から20の範囲なら所持金を反映して対戦画面に表示する() throws Exception {
    List<TestUser> users = joinUsers(3);

    mockMvc.perform(post("/game/start")
        .session(users.get(0).session())
        .param("startingBet", "10"))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/game"));

    assertThat(gameMapper.isStarted(1)).isTrue();
    for (TestUser user : users) {
      assertThat(playerMapper.findByUsername(user.username()).getBalance()).isEqualTo(190);
      mockMvc.perform(get("/game/state").session(user.session()))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.pot").value(30))
          .andExpect(content().string(containsString("掛け金 10")));
    }
  }

  @Test
  void 範囲外の掛け金では開始せずエラーを掛け金欄の近くに表示する() throws Exception {
    List<TestUser> users = joinUsers(3);

    for (String invalidBet : List.of("4", "21")) {
      MvcResult startResult = mockMvc.perform(post("/game/start")
          .session(users.get(0).session())
          .param("startingBet", invalidBet))
          .andExpect(status().is3xxRedirection())
          .andExpect(redirectedUrl("/game"))
          .andExpect(flash().attributeExists("betError"))
          .andReturn();

      mockMvc.perform(get("/game")
          .session(users.get(0).session())
          .flashAttrs(startResult.getFlashMap()))
          .andExpect(status().isOk())
          .andExpect(content().string(containsString("掛け金は5〜20の範囲で入力してください。")));
      assertThat(gameMapper.isStarted(1)).isFalse();
    }
    for (TestUser user : users) {
      assertThat(playerMapper.findByUsername(user.username()).getBalance()).isEqualTo(200);
    }
  }

  @Test
  void 各参加者の操作を対戦参加者全員が同じ状態として確認できる() throws Exception {
    List<TestUser> users = joinUsers(3);
    mockMvc.perform(post("/game/start").session(users.get(0).session()))
        .andExpect(status().is3xxRedirection());

    for (TestUser user : users) {
      mockMvc.perform(post("/game/action")
          .session(user.session())
          .param("action", "CHECK"))
          .andExpect(status().isOk());
    }

    mockMvc.perform(get("/game/state").session(users.get(0).session()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.phase").value("FLOP"))
        .andExpect(jsonPath("$.board.length()").value(3))
        .andExpect(jsonPath("$.players[0].lastAction").value("チェック"));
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

  @Test
  void startedGameRedirectsOtherParticipantsFromWaitingRoomReload() throws Exception {
    List<TestUser> users = joinUsers(3);

    mockMvc.perform(post("/game/start").session(users.get(0).session()))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/game"));

    for (TestUser user : users) {
      mockMvc.perform(get("/waiting-room").session(user.session()))
          .andExpect(status().is3xxRedirection())
          .andExpect(redirectedUrl("/game"));
    }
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
