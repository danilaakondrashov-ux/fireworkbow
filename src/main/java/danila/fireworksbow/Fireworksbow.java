package danila.fireworksbow; // Объявляем пакет, в котором находится класс мода.


import net.minecraft.core.BlockPos; // Целые координаты блока в мире.
import net.minecraft.core.component.DataComponents; // Типы компонентов предмета, включая его имя.
import net.minecraft.network.chat.Component; // Текст для отображения в игре.
import net.minecraft.server.level.ServerLevel; // Мир на стороне сервера.
import net.minecraft.world.entity.LivingEntity; // Живая сущность, способная выстрелить из лука.
import net.minecraft.world.entity.player.Player; // Игрок, для которого выбираем боеприпас.
import net.minecraft.world.entity.projectile.FireworkRocketEntity; // Ракета фейерверка в полёте.
import net.minecraft.world.entity.projectile.Projectile; // Общий класс снарядов.
import net.minecraft.world.item.BowItem; // Базовый класс лука с готовой механикой натяжения.
import net.minecraft.world.item.ItemStack; // Стопка предметов с количеством и свойствами.
import net.minecraft.world.item.Items; // Встроенные предметы Minecraft, включая ракету и кирку.
import net.minecraft.world.level.Level; // Мир на клиенте или сервере.
import net.minecraft.world.level.block.Block; // Тип блока для сравнения с предыдущим попаданием.
import net.minecraft.world.phys.BlockHitResult; // Данные о столкновении с блоком, включая координаты и грань.
import net.neoforged.bus.api.IEventBus; // Шина событий NeoForge.
import net.neoforged.fml.common.Mod; // Аннотация для главного класса мода.
import net.neoforged.neoforge.registries.DeferredRegister; // Отложенная регистрация предметов.

import javax.annotation.Nullable; // Аннотация для параметра, который может быть null.
import java.util.HashMap; // Таблица для быстрого поиска повреждений по координатам.
import java.util.Map; // Интерфейс таблицы, где каждому ключу соответствует значение.
import java.util.WeakHashMap; // Таблица со слабыми ссылками на ключи, чтобы не удерживать выгруженные миры в памяти.
import java.util.function.Predicate; // Функция, которая проверяет условие и возвращает true или false.

@Mod(Fireworksbow.MODID) // Сообщаем NeoForge, какой мод загружает этот класс.
public class Fireworksbow { // Объявляем главный класс мода.
    public static final String MODID = "fireworksbow"; // Общий идентификатор мода и пространства имён его предметов.

    private static final int RESET_TICKS = 400; // Храним урон 400 тиков, то есть 20 секунд при 20 тиках в секунду.
    private static final Map<ServerLevel, Map<BlockPos, Damage>> DAMAGE = new WeakHashMap<>(); // Сначала ищем мир, затем по координатам в этом мире находим повреждение.
    private static int nextCrackId = -1; // Начинаем нумерацию трещин с отрицательного числа, чтобы не мешать игрокам.

    private record Damage(Block block, float progress, int tick, int crackId) {} // В одной записи храним тип блока, долю урона, время удара и номер трещин.

    private static void damageBlock(ServerLevel server, BlockPos pos, LivingEntity shooter, // Для удара по одному блоку принимаем мир, координаты и стрелка.
                                    ItemStack pickaxe, Map<BlockPos, Damage> damage) { // Также получаем кирку для расчёта скорости и таблицу накопленного урона.
        var state = server.getBlockState(pos); // Читаем текущее состояние блока по его координатам.
        float hardness = state.getDestroySpeed(server, pos); // Узнаём твёрдость блока. Чем она выше, тем медленнее идёт добыча.
        if (state.isAir() || hardness < 0) return; // Пропускаем воздух и неразрушаемые блоки вроде бедрока.

        int ticks = server.getRandom().nextInt(3) + 2; // Случайно выбираем 0, 1 или 2 и прибавляем 2. Получаем от 2 до 4 тиков добычи.
        boolean canHarvest = !state.requiresCorrectToolForDrops() || pickaxe.isCorrectToolForDrops(state); // Дроп разрешён, если специальный инструмент не нужен или кирка подходит.
        int divisor = canHarvest ? 30 : 100; // Если canHarvest истинно, берём делитель 30, иначе 100.
        float progress = hardness == 0 ? 1 : pickaxe.getDestroySpeed(state) * ticks / (hardness * divisor); // При нулевой твёрдости сразу получаем 1. Иначе делим скорость кирки за выбранное время на твёрдость и делитель.

        Damage previous = damage.get(pos); // Ищем прошлое попадание по этим координатам. Если его не было, получим null.
        if (previous != null && previous.block() == state.getBlock()) { // Учитываем прошлый удар, только если запись есть и тип блока совпадает.
            progress += previous.progress(); // Прибавляем прошлый урон к урону от новой ракеты.
        } // Заканчиваем суммирование урона.

        int crackId = previous == null ? nextCrackId-- : previous.crackId(); // Для новой записи выдаём текущий номер и уменьшаем счётчик. Для старой сохраняем её номер.
        if (progress >= 1) { // Проверяем, достиг ли суммарный урон 100 процентов.
            damage.remove(pos); // Удаляем накопленный урон сломанного блока.
            server.destroyBlockProgress(crackId, pos, -1); // Стадия −1 убирает трещины с экрана.
            server.destroyBlock(pos, canHarvest, shooter); // Ломаем блок от имени стрелка. canHarvest управляет выпадением предметов.
        } else { // Если урона пока недостаточно, оставляем блок на месте.
            damage.put(pos, new Damage(state.getBlock(), progress, server.getServer().getTickCount(), crackId)); // Запоминаем урон и текущий тик, чтобы следующий удар продолжил добычу.
            server.destroyBlockProgress(crackId, pos, (int) (progress * 10)); // Умножаем долю урона на 10 и отбрасываем дробную часть для выбора стадии трещин от 0 до 9.
        } // Завершаем выбор между разрушением и обновлением трещин.
    } // Заканчиваем обработку одного блока.

    private static void damageImpactArea(ServerLevel server, LivingEntity shooter, BlockHitResult hit) { // Получаем серверный мир, стрелка и данные о попадании для обработки квадрата 3×3.
        int tick = server.getServer().getTickCount(); // Узнаём, сколько тиков прошло с запуска сервера.
        var damage = DAMAGE.computeIfAbsent(server, level -> new HashMap<>()); // Берём таблицу этого мира или создаём пустую при первом попадании.
        damage.values().removeIf(entry -> tick - entry.tick() >= RESET_TICKS); // Удаляем записи, которым уже 400 тиков или больше.
        BlockPos center = hit.getBlockPos(); // Блок, в который попала ракета, становится центром квадрата.
        ItemStack pickaxe = new ItemStack(Items.NETHERITE_PICKAXE); // Создаём кирку только для расчётов. Игроку она не выдаётся.
        for (int a = -1; a <= 1; a++) { // Перебираем три смещения по первой оси от −1 до 1, каждый раз прибавляя единицу.
            for (int b = -1; b <= 1; b++) { // Для каждого a перебираем три значения b. Всего получаем девять пар.
                BlockPos pos = switch (hit.getDirection().getAxis()) { // Выбираем плоскость квадрата по оси, перпендикулярной грани попадания.
                    case X -> center.offset(0, a, b); // Для восточной или западной стены оставляем X на месте и меняем Y и Z.
                    case Y -> center.offset(a, 0, b); // Для пола или потолка оставляем Y на месте и меняем X и Z.
                    case Z -> center.offset(a, b, 0); // Для северной или южной стены оставляем Z на месте и меняем X и Y.
                }; // Завершаем switch и записываем выбранные координаты в pos.
                if (server.mayInteract(shooter, pos)) { // Проверяем, разрешает ли сервер стрелку взаимодействовать с этим блоком.
                    damageBlock(server, pos, shooter, pickaxe, damage); // Рассчитываем повреждение блока в текущей точке квадрата.
                } // Заканчиваем проверку разрешения.
            } // Переходим к следующему значению b.
        } // После трёх значений b переходим к следующему a.
    } // Завершаем обработку всей области попадания.



    public Fireworksbow(IEventBus bus) { // При загрузке мода NeoForge передаёт конструктору шину событий.
       var items = DeferredRegister.createItems(MODID); // Готовим список предметов для регистрации под именем нашего мода.
       items.registerItem("firework_bow",properties -> new BowItem( // Регистрируем firework_bow. Функция после стрелки создаёт лук с переданными свойствами.
               properties.durability(400) // Устанавливаем максимальную прочность лука в 400 единиц.
                       .component(DataComponents.ITEM_NAME, Component.literal("fireworks bow")) // Задаём имя, которое игрок увидит в инвентаре.
       ){ // Закрываем вызов конструктора BowItem и начинаем описывать особое поведение этого лука.
           @Override // Просим компилятор проверить, что такой метод уже есть у родительского класса.
           public Predicate <ItemStack> getAllSupportedProjectiles(){ // Возвращаем функцию проверки боеприпаса для лука.
               return stack -> stack.is(Items.FIREWORK_ROCKET); // Принимаем только стопки ракет фейерверка.

           } // Завершаем выбор подходящих боеприпасов.
           @Override // Переопределяем выбор боеприпаса для творческого режима.
           public ItemStack getDefaultCreativeAmmo(@Nullable Player player, ItemStack bow) { // Получаем игрока и лук. Аннотация Nullable допускает отсутствие игрока.
               return new ItemStack(Items.FIREWORK_ROCKET); // Возвращаем одну ракету как стандартный боеприпас.
           } // Завершаем выбор ракеты для творческого режима.
           @Override // Заменяем стандартный способ создания снаряда.
           protected Projectile createProjectile( // Объявляем метод, который вернёт готовый к запуску снаряд.
                   Level level , LivingEntity shooter, // Принимаем мир выстрела и стреляющую сущность.
                   ItemStack bow,ItemStack ammoStack, // Получаем сам лук и выбранную стопку боеприпасов.
                   boolean critical // Флаг критического выстрела предусмотрен базовым методом. Здесь мы его не используем.
                   ){ // Закрываем список параметров и начинаем тело метода.
               return new FireworkRocketEntity(level,ammoStack,shooter, // Создаём ракету в этом мире и передаём ей свойства боеприпаса и владельца.
                       shooter.getX(),shooter.getEyeY()-0.15,shooter.getZ(),true) { // Начинаем полёт на 0,15 блока ниже глаз. true включает режим выстрела из арбалета.
                   @Override // Меняем обработку попадания только у ракет, созданных этим луком.
                   protected void onHitBlock(BlockHitResult hit) { // Получаем данные удара. Пропускаем стандартную обработку, чтобы ракета со звёздочкой не взорвалась.
                       if (level() instanceof ServerLevel server) { // Проверяем, что мы на сервере, и даём серверному миру имя server.
                           damageImpactArea(server, shooter, hit); // Наносим урон блокам в квадрате 3×3 вокруг точки удара.
                           discard(); // Удаляем ракету из мира после удара.
                       } // Завершаем действия на сервере.
                   } // Завершаем обработку столкновения с блоком.
               }; // Заканчиваем описание ракеты и выражение return.
           } // Завершаем метод создания снаряда.
       }); // Заканчиваем описание лука и закрываем вызов registerItem.
       items.register(bus); // Подключаем список предметов к шине событий для регистрации.
    } // Завершаем конструктор мода.
} // Закрываем главный класс.
