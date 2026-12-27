package studio.hvoya.sorter.plan;

/**
 * Вид предмета: всё, что складывается в одну стопку (сам предмет вместе с компонентами или NBT).
 *
 * @param type номер предмета в игре
 * @param name название на языке игрока
 * @param max  сколько штук помещается в ячейку
 */
public record Kind(int type, String name, int max) {
}
