package uno.advance_team07.game;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.mybatis.spring.boot.test.autoconfigure.MybatisTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;

import uno.advance_team07.auth.UserMapper;

@MybatisTest
class GameMapperTest {

  @Autowired
  private GameMapper gameMapper;

  @Autowired
  private UserMapper userMapper;

  @Autowired
  private JdbcTemplate jdbcTemplate;

  @Test
  void 初期状態では参加者がいなく対戦開始前である() {
    assertThat(gameMapper.findParticipants(1)).isEmpty();
    assertThat(gameMapper.isStarted(1)).isFalse();
  }

  @Test
  void 参加者をDBに保存して一覧取得できる() {
    userMapper.insert("game-mapper-user", "encoded-password");

    int inserted = gameMapper.insertParticipant(1, "game-mapper-user");

    assertThat(inserted).isEqualTo(1);
    assertThat(gameMapper.findParticipants(1)).containsExactly("game-mapper-user");
  }

  @Test
  void 参加者の退出をDBに保存できる() {
    userMapper.insert("game-mapper-leave-user", "encoded-password");
    gameMapper.insertParticipant(1, "game-mapper-leave-user");

    int deleted = gameMapper.deleteParticipant(1, "game-mapper-leave-user");

    assertThat(deleted).isEqualTo(1);
    assertThat(gameMapper.findParticipants(1)).doesNotContain("game-mapper-leave-user");
  }

  @Test
  void 対戦開始状態をDBに保存できる() {
    int updated = gameMapper.markStarted(1);

    assertThat(updated).isEqualTo(1);
    assertThat(gameMapper.isStarted(1)).isTrue();
  }

  @Test
  void 参加者一覧は登録順に取得できる() {
    List<String> usernames = List.of(
        "game-mapper-order-first",
        "game-mapper-order-second",
        "game-mapper-order-third");
    usernames.forEach(username -> userMapper.insert(username, "encoded-password"));
    usernames.forEach(username -> gameMapper.insertParticipant(1, username));

    assertThat(gameMapper.findParticipants(1)).containsExactlyElementsOf(usernames);
  }

  @Test
  void 同じ参加者を二重登録すると一意制約違反になる() {
    userMapper.insert("game-mapper-duplicate-user", "encoded-password");
    gameMapper.insertParticipant(1, "game-mapper-duplicate-user");

    assertThatThrownBy(() -> gameMapper.insertParticipant(1, "game-mapper-duplicate-user"))
        .isInstanceOf(DuplicateKeyException.class);
  }

  @Test
  void 登録されていないユーザーを参加者にすると外部キー制約違反になる() {
    assertThatThrownBy(() -> gameMapper.insertParticipant(1, "missing-game-mapper-user"))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void gameId引数で参加者と対戦状態を別々に扱える() {
    jdbcTemplate.update("INSERT INTO games (game_id, started) VALUES (?, FALSE)", 2);
    userMapper.insert("game-mapper-room-two-user", "encoded-password");

    gameMapper.insertParticipant(2, "game-mapper-room-two-user");
    gameMapper.markStarted(2);

    assertThat(gameMapper.findParticipants(1)).isEmpty();
    assertThat(gameMapper.findParticipants(2)).containsExactly("game-mapper-room-two-user");
    assertThat(gameMapper.isStarted(1)).isFalse();
    assertThat(gameMapper.isStarted(2)).isTrue();
  }
}
