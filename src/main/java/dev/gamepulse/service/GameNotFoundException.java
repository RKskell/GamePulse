package dev.gamepulse.service;

public class GameNotFoundException extends RuntimeException {
    public GameNotFoundException() {
        super("등록된 게임을 찾을 수 없습니다.");
    }
}
