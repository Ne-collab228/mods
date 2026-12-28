package studio.hvoya.lyra.logic;

import com.google.gson.JsonObject;

/** Ответ на команду. error — код из протокола, message — текст для игрока (может быть пустым). */
public record Result(boolean ok, String error, String message, JsonObject body) {
    public static Result failed(String code) {
        return new Result(false, code, "", new JsonObject());
    }
}
