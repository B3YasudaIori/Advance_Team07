package uno.advance_team07.game;

import java.util.List;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface GameMapper {

  @Select("SELECT username FROM game_participants WHERE game_id = #{gameId} ORDER BY participant_id")
  List<String> findParticipants(@Param("gameId") int gameId);

  @Select("SELECT started FROM games WHERE game_id = #{gameId}")
  boolean isStarted(@Param("gameId") int gameId);

  @Insert("INSERT INTO game_participants (game_id, username) VALUES (#{gameId}, #{username})")
  int insertParticipant(@Param("gameId") int gameId, @Param("username") String username);

  @Delete("DELETE FROM game_participants WHERE game_id = #{gameId} AND username = #{username}")
  int deleteParticipant(@Param("gameId") int gameId, @Param("username") String username);

  @Update("UPDATE games SET started = TRUE WHERE game_id = #{gameId}")
  int markStarted(@Param("gameId") int gameId);

  @Update("UPDATE games SET started = FALSE WHERE game_id = #{gameId}")
  int markWaiting(@Param("gameId") int gameId);

  @Delete("DELETE FROM game_participants WHERE game_id = #{gameId}")
  int deleteAllParticipants(@Param("gameId") int gameId);
}
