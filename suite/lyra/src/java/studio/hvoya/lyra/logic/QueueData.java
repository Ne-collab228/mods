package studio.hvoya.lyra.logic;

import java.util.List;

/**
 * Кусок очереди: offset — номер первого в полной очереди, index — номер текущего там же,
 * total — длина полной очереди (0 — Lyra не прислала).
 */
public record QueueData(int index, int offset, List<Track> items, int total) {
    public static final QueueData EMPTY = new QueueData(-1, 0, List.of(), 0);
}
