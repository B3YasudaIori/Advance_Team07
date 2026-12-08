package uno.advance_team07.game;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

@ExtendWith(MockitoExtension.class)
class WaitingRoomTest {

  @Mock
  private GameMapper gameMapper;

  @Mock
  private WaitingRoomEventService eventService;

  @Mock
  private BettingService bettingService;

  @ParameterizedTest
  @CsvSource({
      "2, TOO_FEW_PLAYERS",
      "3, STARTED",
      "4, STARTED",
      "5, TOO_MANY_PLAYERS"
  })
  void 人数が3人から4人の場合だけ対戦を開始できる(
      int participantCount, Game.StartResult expectedResult) {
    when(gameMapper.isStarted(1)).thenReturn(false);
    when(gameMapper.findParticipants(1)).thenReturn(
        IntStream.range(0, participantCount).mapToObj(index -> "player-" + index).toList());
    Game game = new Game(gameMapper);

    assertThat(game.start()).isEqualTo(expectedResult);

    if (expectedResult == Game.StartResult.STARTED) {
      verify(gameMapper).markStarted(1);
    } else {
      verify(gameMapper, never()).markStarted(1);
    }
  }

  @Test
  void 参加者以外は対戦を開始できない() {
    Game game = mock(Game.class);
    when(game.isParticipant("outsider")).thenReturn(false);
    GameController controller = new GameController(game, eventService, bettingService);
    RedirectAttributes redirectAttributes = new RedirectAttributesModelMap();

    String result = controller.start(() -> "outsider", 5, redirectAttributes);

    assertThat(result).isEqualTo("redirect:/waiting-room");
    assertThat(redirectAttributes.getFlashAttributes().get("message"))
        .isEqualTo("参加者のみ対戦を開始できます。");
    verify(game, never()).start();
  }
}
