# Changelog

## 0.9.1.10-alpha — Great Fireball reworked, training of all five elements with paper, Three Stars at a tree, kicks, freer seal skipping, requirements without ranks / Огненный шар переработан, тренировка всех пяти стихий бумагой, «Три звезды» у дерева, удары ногами, свободный пропуск печатей, требования без рангов

### English

- Move icons near the crosshair are more transparent (0.45 instead of 0.7). Holding Ctrl shows the dash icon (Ctrl + jump) whenever a dash would really work; holding Shift shows the jump icon also for a plain chakra leap, not only with a highlighted spot.
- Element wheel is 1.6 times bigger: fusions are 32 interface points, one to one with their pictures, the rest in proportion, same layout. Where it does not fit with its labels (small window, large interface scale) the whole wheel shrinks: 1920×1080 at scale 2 is the full 1.6, at scale 3 about 1.26, at scale 4 the same as before.
- Byakugan: the jump and dash target highlight is in colour (other block outlines stay grey); the ghost crosshair is bluish and denser.
- Byakugan sees mobs differently: an ordinary mob shows one chakra point in the middle of its body, always on top of the body (spiders, slimes and chickens no longer hide it); the training dummy and humanoid mobs (zombies, skeletons, piglins, villagers, illagers, witches) show all 12 points, like players. Sharingan and the ordinary Bird are unchanged.
- Fireball: keeping it after it has grown now costs chakra in creative mode too (the cast already did), and at least 4% of your full reserve a second, so a full reserve holds it about 22 s at most at any rank. A novice is unchanged (7 s), a Jonin goes from 40–60 s to about 20 s, a God of shinobi from 16–28 minutes to about 22 s. New server setting fireHoldFloor (0.04).
- Great Fireball (artist): at the ground the fire tears into tongues and spreads over the tops of blocks and water instead of being cut by them; it bursts against the ground, a step or a wall instead of hiding inside, rests on water, and shrinks against a close wall so it no longer fills the screen; turning the head leaves cooling shreds for 0.4 s, on the ground they burn out in 0.7 s. Steam over water is smaller and sparser, and the one who breathes the fire sees no steam within 3 blocks of the eyes, so it no longer covers the screen.
- Animations (animator): kicks along the line (round, spinning, bottom up, top down), a sharp recoil, the arm held back straight; in first person the hands in meditation, at the open wheel and in the Cross stand lower.
- Great Fireball (artist): on a fast swing of the head the sphere no longer falls apart into squares, and the trail in the air stays attached to it.
- Fireball breath (animator): while chakra flows into the Tiger the body takes a breath, shoulders spread, leaning back a little; on the exhale the right hand is at the mouth and the left leg forward; in first person the hand is at the bottom right and the crosshair stays free.
- Seal wheel: a seal held long enough counts even if the cursor left it between two frames (at 15–30 fps quick chains lost seals), with half a frame of tolerance, and seals the cursor only flew over are never counted. The seal click is louder and each next seal in the chain sounds a little higher. The cursor is larger: white middle, coloured ring, dark outline (also in the clone wheel).
- Leaf exercise: the artist's own leaf picture (torn while the flow is too strong), the same for any foliage; in first person it lies in the top third of the screen facing you, the same size at any field of view. Above the hotbar until the flow has been steady for a few seconds: "Hold R to strengthen the flow, release it to weaken. Keep the leaf lying still", and "Too weak" / "Too strong"; after three steady series it stops.
- While a point is charged through its seal (right button on a stance seal in the wheel) the seal is folded in the hands, for you and for others (God-level seals stay hidden from others); a strike breaks it for a moment, releasing the button ends it.
- Leaf exercise: darker leaf pictures; in first person the leaf takes the light where you stand and no longer glows at night.
- Rinnegan with tomoe (Sasuke's): a new eye look, appearance only, no abilities of its own, same capacity as the plain Rinnegan. The artist's own drawing: six tomoe on two rings in both eyes. Kurama's eyes in the cloak and in tailed beast mode now share the usual eye shape, slightly smaller with a thin dark outline; the Rinne-Sharingan looks as it did in 0.9.1.9 again.
- Rasengan and Chidori say how they are made: on the scroll, in the Techniques tab and when the attempt fails (Rasengan with an element chosen; alone without enough chakra control).
- Seal skipping is simpler: any seal that is in your stance can be skipped, no charge needed (the last three are always made, how many by control as before). In the seal wheel stance seals have a blue outline; with the scroll unrolled the ones you can skip right now have a double pulsing outline. The unrolled scroll explains the rule and lists them.
- Transformation: the scroll and the first three transformations tell where to pick the form (meditation, menu K, Techniques tab); the form strip there has a frame and a "Click a form to choose it" line.
- Elements are learned with plain paper: paper in hand, Alt can pick a closed element too (for training only), seal wheel, right-click on Monkey: the sheet is held in both hands in front of the eyes, the mouse moves the chakra, the chakra key plays the game and does not charge the stance. Wind: two streams from the hands meet at a wandering point; keep the chakra on it and press in the moment they meet to grow the cut, a miss tears the edge; 12 hits cut the sheet (counts), 3 misses rip it out (does not count, no progress lost). Each sheet spends one paper, each press some chakra. Your own element opens after 10 good sheets, any other after 30, Intellect divides by 1.5; no rank thresholds any more, old chakra paper attempts count. The chakra paper now only shows which element comes easiest (two with the Third nature genome); opening at once as before is a server option. Water, fire, lightning and earth: see below.
- Three Stars at a tree: empty hand, right-click a trunk (at least two logs tall, within two blocks). A notch appears on the bark with a shrinking circle for the time left; hold right-click and draw your own line across it with the mouse: a cross is a strike. Three strikes with the right, three with the left make a series; each clean series is a bit faster. A hit thuds, rustles and drops leaves from the crown; a miss or a late one slaps and the rhythm starts over. A clean series adds body strength and a little hunger, no chakra is spent, the tree stays whole. Leave by stepping away, left-click or taking damage. The paper sheet of element training is now seen by others (arms forward); the result of the first and of a failed sheet stays 3 s; the hint is above the sheet.
- Requirements no longer name ranks: "Not enough chakra control", and right at the threshold "Almost: just a little chakra control missing"; on the scroll "Not enough chakra control for this technique yet"; Rasengan says a shadow clone nearby needs noticeably less; the Tiger hint for C-rank techniques says a single Tiger may help. Rank labels of your own abilities (meditation, journal) and the technique letter on the scroll stay.
- Water on the paper sheet: hold the chakra key and carry the wet spot from hand to hand and back; six passes soak the sheet. Too fast and the spot fades and dries, too slow or standing still and the edges go soft and tear.
- Fire on the paper sheet: the ember breathes; push the mouse away while it flares, pull back to let it cool, like pumping a swing, each time a bigger swing. Overdone and it darkens and smokes, too little and it dims; enough good pushes and the sheet catches fire.
- Lightning on the paper sheet: hold the chakra key and wait; a spark flashes somewhere, jerk onto it and release while it burns (the window shrinks). Eight sparks crumple the sheet; a missed spark blackens and burns it.
- Earth on the paper sheet: press the chakra into the dark spot; the sheet jolts and knocks the mouse off. While you hold on, rot spreads; slip off too long and it dries. Rotted through, the sheet crumbles. All five elements can now be trained with paper.

### Русский

- Значки движений у прицела прозрачнее (0,45 вместо 0,7). Зажат Ctrl — значок рывка (Ctrl + пробел), когда рывок правда сработает; зажат Shift — значок прыжка и для обычного прыжка на чакре, не только с подсвеченным местом.
- Колесо стихий в 1,6 раза крупнее: слияния — 32 точки интерфейса, один к одному с картинкой, остальное в той же пропорции, раскладка прежняя. Где с подписями не помещается (маленькое окно, крупный масштаб), колесо уменьшается целиком: на 1920×1080 при масштабе 2 — все 1,6, при 3 — около 1,26, при 4 — как раньше.
- Бьякуган: подсветка цели прыжка и рывка цветная (остальные рамки блоков серые), призрачный прицел голубоватый и плотнее.
- Бьякуган видит мобов иначе: у обычного моба одна точка чакры в середине тела, всегда поверх тела (паук, слизень, курица её больше не прячут), у манекена и человекоподобных (зомби, скелеты, пиглины, жители, разбойники, ведьмы) — все 12, как у игроков. Шаринган и обычная Птица не менялись.
- Огненный шар: удержание после роста теперь платное и в творческом режиме (каст там и так был платным) и стоит не меньше 4% полного запаса в секунду — полного запаса хватает примерно на 22 с на любом ранге. Новичок как был (7 с), Джонин — с 40–60 с до ~20 с, Бог шиноби — с 16–28 минут до ~22 с. Новая настройка сервера fireHoldFloor (0,04).
- Огненный шар (художник): у земли огонь рвётся языками и стелется по верху блоков и воды, а не обрезается ими; разбивается о землю, ступеньку или стену, а не прячется в них, ложится на воду, а у стены вплотную становится меньше и не закрывает экран; при повороте головы 0,4 с висят остывающие клочья, на земле догорают 0,7 с. Пар над водой мельче и реже, а тому, кто выдыхает, его не видно ближе 3 блоков к глазам — экран он больше не закрывает.
- Анимации (аниматор): удары ногами по линии (круговой, вертушка, снизу вверх, сверху вниз), резкий отскок, отведённая рука прямая; от первого лица руки в медитации, у открытого колеса и в Кресте стоят ниже.
- Огненный шар (художник): при быстром повороте головы шар больше не рассыпается на квадратики, след в воздухе держится за ним.
- Выдох огненного шара (аниматор): пока чакра вливается в Тигра, тело набирает воздух — плечи расходятся, немного отклоняется назад; на выдохе правая рука у рта, левая нога впереди; от первого лица кисть внизу справа, прицел свободен.
- Колесо печатей: печать, которую продержали положенное, засчитывается, даже если курсор ушёл с неё между кадрами (при 15–30 кадрах быстрые цепочки теряли печати), с допуском в полкадра; печати, над которыми курсор только пролетел, не засчитываются. Щелчок печати громче, и каждая следующая в цепочке чуть выше. Курсор крупнее: белая середина, цветное кольцо, тёмный контур (и в колесе клонов).
- Упражнение с листиком: свой рисунок листа (рваный при слишком сильном потоке), один для любой листвы; от первого лица он в верхней трети экрана, лицом к вам, одного размера при любом поле зрения. Над полосой предметов, пока поток не был ровным несколько секунд: «Держи R, чтобы усилить поток, отпусти, чтобы ослабить. Листик должен лежать спокойно», и «Слишком слабо» / «Слишком сильно»; после трёх ровных серий подсказка пропадает.
- Пока точка заряжается через свою печать (ПКМ по печати стойки в колесе), эта печать сложена в руках — видно себе и другим (печать уровня Бога другим не видна); удар ненадолго прерывает, отпускание ПКМ снимает.
- Упражнение с листиком: лист темнее; от первого лица он освещён светом с места, где стоишь, и ночью больше не светится.
- Риннеган с томоэ (как у Саске): новый вид глаз, только внешний, без своих способностей, по вместимости как обычный риннеган. Свой рисунок от художника: шесть томоэ на двух кольцах в обоих глазах. Глаза Курамы в покрове и у хвостатого теперь той же формы, что обычный глаз, чуть меньше и с тонким тёмным контуром; риннешаринган снова выглядит как в 0.9.1.9.
- Расенган и Чидори объясняют, как их сделать: в свитке, во вкладке «Техники» и при неудачной попытке (Расенган с выбранной стихией; одному без нужного контроля чакры).
- Пропуск печатей проще: пропустить можно любую печать, которая есть в стойке, заряжать её не нужно (три последние складываются всегда, сколько — по контролю, как раньше). В колесе печатей у печатей стойки голубая обводка, при развёрнутом свитке у тех, что можно пропустить прямо сейчас, — двойная и пульсирует. Развёрнутый свиток объясняет правило и перечисляет их.
- Превращение: свиток и первые три превращения подсказывают, где выбрать облик (медитация, меню K, вкладка «Техники»); полоса обликов там в рамке, под ней «Нажми на облик, чтобы выбрать».
- Элементы учат обычной бумагой: бумага в руке, на Alt можно выбрать и закрытую стихию (только для тренировки), колесо печатей, ПКМ на Обезьяне — лист перед глазами в двух руках, мышь водит чакрой, R — сама игра, стойку не заряжает. Ветер: от рук идут два потока и сходятся в гуляющей точке; держи чакру на ней и жми R в миг встречи — разрез растёт, промах надрывает край; 12 попаданий — лист разрезан (в счёт), 3 промаха — лист вырвало (не в счёт, прогресс не отнимается). Бумага уходит за каждый лист, чакра — за каждое нажатие. Родная стихия открывается за 10 удачных листов, любая другая за 30, «Интеллект» делит на 1,5; порогов ранга больше нет, прежние попытки листиком засчитаны. Листик чакры теперь только показывает, какая стихия даётся легче (с геномом «Третья стихия» — две); открывать сразу, как раньше, можно включить на сервере. Вода, огонь, молния и земля — ниже.
- «Три звезды» у дерева: пустая рука, ПКМ по стволу (от двух брёвен, ближе двух блоков). На коре зарубка (снизу, сверху, снизу), вокруг неё сжимается круг — сколько осталось; зажав ПКМ, проводишь мышью свою черту поперёк — крестик, удар. Три удара правой, три левой — серия; каждая чистая серия чуть быстрее. Попал — глухой стук, шорох и листья из кроны; мимо или не успел — сухой шлепок, ритм заново. Чистая серия прибавляет телесную силу и немного голода, чакра не тратится, дерево цело. Выход: отойти, ЛКМ, урон. Лист бумаги в тренировке стихий теперь видят и другие (руки вытянуты вперёд); итог первого и неудачного листа виден 3 с; подсказка — над листом.
- Требования без названий рангов: «Не хватает контроля чакры», а у самого порога — «Почти получилось, контроля чакры чуть не хватает»; в свитке — «Контроля чакры для этой техники пока не хватает»; у Расенгана — что с теневым клоном нужно заметно меньше; Тигр для техник ранга C — «может помочь одиночный Тигр». Подписи рангов своих умений в медитации и дневнике и буква ранга техники на свитке остались.
- Вода на листе бумаги: держишь клавишу чакры и ведёшь мокрое пятно из руки в руку и обратно; шесть проходов — лист промок. Слишком быстро — пятно светлеет и сохнет, слишком медленно или стоишь — края раскисают и лист рвётся.
- Огонь на листе бумаги: уголёк дышит; толкаешь мышь от себя, пока разгорается, на себя — остыть, как качели, и каждый раз размах побольше. Перестарался — темнеет и дымит, мало — тускнеет; хватит удачных толчков — лист загорается.
- Молния на листе бумаги: держишь клавишу чакры и ждёшь; где-то вспыхивает искра — рывком на неё и отпусти, пока горит (окно сужается). Восемь искр — лист смялся; пропустил искру — почернел и сгорел.
- Земля на листе бумаги: давишь чакрой в тёмное пятно, лист дрожит толчками и сталкивает мышь. Пока держишься — расползается гниль; сорвался надолго — подсохло. Сгнил — рассыпался. Теперь бумагой учатся все пять стихий.

### Что проверить

- Ctrl и Shift на земле: появляются ли значки рывка и прыжка, читаются ли они на снегу и ночью при 0,45.
- Колесо стихий на вашем масштабе 3: стало ли достаточно крупным (на 1080p оно растёт только до ~1,26 — дальше не влезают подписи).
- Бьякуган: цветная ли подсветка цели при Ctrl/Shift, виден ли голубой прицел; корова — одна точка, зомби, житель и манекен — двенадцать.
- Огненный шар в творческом и в выживании: тратится ли чакра на удержание, гаснет ли шар примерно через 20 с с полного запаса.
- Огонь у земли, на склоне, у воды, под низким потолком; след при резком повороте.
- Удары ногой в бою с другим игроком; руки от первого лица в медитации и в Кресте.
- Огненный шар: вдох в Тигре и рука у рта на выдохе, со стороны и своими глазами; быстрый поворот головы с шаром в воздухе.
- Чидори быстро: засчитывается ли каждая печать и слышен ли щелчок; видно ли курсор на снегу и ночью.
- Листик: где он теперь от первого лица, понятна ли подсказка, нравится ли рисунок.
- Свитки Чидори, Расенгана и Превращения: понятно ли, как сделать; видна ли в колесе голубая обводка у печатей стойки и не путает ли двойная при свитке.
- Заряд точки через печать: сложены ли руки, со стороны и у друга.
- Где выбрать облик Превращения: медитация, меню K, вкладка «Техники».
- Тренировка бумагой (ветер): с бумагой в руке выбрать на Alt закрытый ветер, колесо, ПКМ на Обезьяне. Читается ли лист в руках, понятно ли, куда вести чакру и когда жать R; не мешает ли это кунаю и листику на лбу через Обезьяну; камера возвращается после каждого выхода; лист из старого сохранения 0.9.1.9 — прежние попытки листиком засчитаны.
- «Три звезды»: начинается ли ПКМ по стволу пустой рукой и не мешает ли зацепу за стену (Shift + ПКМ), стойке тайдзюцу и зарядке точки; видна ли зарубка и черта на коре днём и ночью; успеваешь ли рисовать и не слишком ли быстро ускоряется.
- Вода, огонь, молния, земля на бумаге: понятно ли без цифр, что делать (подсказка сверху первые три листа); не слишком ли строго или легко; хватает ли ~45 с на лист; при низком FPS.

## 0.9.1.9-alpha — technique ranks, single seals reworked, element wheel with fusions, Chidori with 11 seals, Transformation, control exercises, new fight, seal and running animations / Ранги техник, новые одиночные печати, колесо стихий со слияниями, Чидори из 11 печатей, Превращение, упражнения на контроль, новые анимации боя, печатей и бега

### English

- Move icons right of the crosshair: a row for each move that would work if you pressed its key right now — bounce off a mob (jump), grab or pull up (Shift), jump to the highlighted spot (Shift + jump, while Shift is held), jump off a wall (jump), slide (Shift on the run), roll (Shift just before landing), strike from flight (left click at the highlighted enemy) — the artist's 12×12 icon with the key next to it, as dense as the icon ("Shift + Space"; key name with a one-pixel shadow so it reads on snow). They ask the very checks the moves use, so the hint and the move can't disagree. Dashes have their crosses and the tempo hop its vignette, so they get no icon. Replaces the faint Shift hint (never two labels at once). On by default, switch in Screen → "Moves near the crosshair".
- Groundwork for control exercises (leaf on the forehead, tree, water), server side only: how to control them is not decided yet, so there are no keys and no look. You keep a chakra flow near a level that slowly wanders; while you really steer it (it moved in the last 3 seconds) and stay close, control and yin volume grow by 0.0002 a second, 1.5× after 10 seconds in a row without a mistake. Far off for a second — the exercise breaks. A flow nobody moves gives nothing. During an exercise, water, snow and walls add no control or volume on top (agility from them as before). The level wanders slowest on the leaf (from Academy, the easiest), faster on the tree, fastest on water. The exercise costs no chakra. Server configs: drillGrowth, drillClean, and the thresholds drillCleanError (0.12), drillFail (0.35), drillFailSeconds (1), drillIdle (3), drillCleanAfter (10). Genin → Chunin: about 12 minutes clean, about 19 with a slip every 8 seconds.
- With the "Third nature" genome the chakra paper names and opens your first element right away, from Academy, with no Chunin control needed; its hint says so instead of mentioning Chunin. Others keep the old threshold. The second element (Jonin), the third (Sannin) and their 30 tries are unchanged.
- Groundwork for the fourth element, server side only: a fusion of two of your three open elements, only with the "Third nature" genome (lava = fire + earth, ice = water + wind, wood = water + earth, storm = lightning + water; the list is easy to extend). If several fit, the player picks one, once. The choice is saved, survives death and is synced, but nothing shows it yet and it has no effect; for now only an operator can pick it: /chakrajutsu fusion <player> [choose <fusion>]. Old saves simply have none.
- A placed cake now restores chakra: each slice gives the same as ordinary food with the same nutrition (2, like a cookie). A cake with a candle too.
- Control exercises are playable: leaves in hand, seal wheel, RMB on Monkey (like charging a kunai) puts a leaf on your forehead; the item is not used up. The same again, a hit or damage takes it off. On the ground it is the leaf, on a wall with Snake the tree, on water with Snake the water (Snake holds you at no cost of its own). With the leaf on, R only steers the exercise flow: held it rises, released it falls; it does not charge the stance. The flow costs chakra (a novice's full reserve lasts about 3 minutes); out of chakra or a slip and the leaf falls. Just standing with the leaf gives 15% of the growth and never slips. No bars or numbers: a weak flow makes the leaf tremble and slide, a strong one tears its edges; on a wall you slide down or the block cracks and pushes you off; on water you sink or splash and get tossed up. The leaf is drawn from the leaves you held and is visible to others. Water and walls no longer grow chakra volume directly; standing still on them grows 15% of the control gained while moving. New server settings: drillCost, drillIdleShare, surfaceStandShare.
- Techniques have ranks E, D, C, B, A, S (misfire on the first try 10% x rank). The letter is on the scroll icon in the inventory and hotbar, in its description, in the technique list, the journal and the unrolled scroll in the wheel. Each technique needs a control level: below it the technique does not come out at all (the concentration seal does not count), with a short hint like "needs Chunin"; the scroll description says it too. Clone and Substitution E; Body Flicker D (control 0.05); Mist D, Breakthrough, Fireball, Lightning Strike C (Chunin); Earth Wall, Shadow Clone, Fire Annihilation, Water Dragon B (Chunin); Chidori A (Jonin); Rasengan A (Sannin, Jonin with a shadow clone). Control grows from the seals actually folded (0.0004 x rank x seals; skipped seals do not count). Chakra volume grows from all chakra spent, yin and yang (chakra given back is taken off, at most one full reserve per 5 minutes); the old growth from techniques, scroll training and the exhaustion cycle is gone. The scroll leads seal by seal for the first 3 successes, then the seals blink in order when the wheel opens, then it only shows how many of each; at a quarter of N it rolls itself up and unrolling it again gives nothing. Without the scroll, mastery grows half as fast until a quarter of N. The Intellect genome masters techniques 1.5x faster (a fireball in 22 instead of 32). All numbers are server settings (jutsuRanks and nearby).
- Techniques cast without a seal chain also grow control: Shadow Clone counts as 1 seal (the cross), Rasengan as 3 (server settings next to jutsuRanks). Body Flicker by double tap follows the same control threshold (0.05) as with seals; below it nothing happens and the hint says to train chakra control. Ordinary movement dashes are not affected. Flicker without seals does not grow control.
- Element wheel (Alt): the selected element is clearly visible: it is bigger, with a white hexagonal frame and a glow of its colour; other open elements are smaller and dimmer, closed ones dimmer still and with a lock. With the wheel closed, the selected element hexagon sits above the body scheme, left of the single-seal icons (nothing for plain chakra). Fusion data now has nine entries: lava, ice, wood, storm, steam (boil), scorch, explosion, magnetism and dust (three elements, picture only for now); all are locked. Icons next to the crosshair are smaller without redrawing: a pixel of the 12x12 picture takes N-1 screen pixels at GUI scale N, placed on whole pixels; the mouse icon and row spacing follow.
- Element wheel: an outer ring with all nine fusions (locked, visible to everyone); pointing the mouse beyond the five elements highlights a fusion and shows its name with "later", without changing the choice. Thin lines run from each fusion to the elements it is made of (three for dust), and gold arrows between the five elements show which beats which (the same rule as in combat: fire, wind, lightning, earth, water, fire). Lines, arrows and the element badge each have their own switch in the screen settings. The whole wheel shrinks when the window is too small.
- Element wheel: a locked element now shows its lock in the corner, like the fusions, and is a little brighter, so its glyph is readable; names stay only by the open elements, a locked one shows its name when pointed at. Screen settings: the list of switches scrolls with the mouse wheel (it no longer runs off the sheet), and the three new switches have short names.
- Single seals got new numbers (chakra · seconds · cooldown): Rat 3 · 6 · 25, Ox 5 · 4 · 20, Tiger 4 · cooldown 4 (its boost waits 10 s for the next jump), Hare 2 · 8 · 20, Dragon 5 · 15 · 35, Snake 4 · 12 · 25, Horse 3 · 10 · 25, Ram free · 5 · 30 (gives back 4% of the yin reserve a second while you stand), Bird 3 · 5 · 20, Dog 4 · 2.5 · 15, Boar 5 · cooldown 8. A server config that still holds the old default values gets the new ones once, on load (key soloDefaultsVersion); values changed by hand stay. In meditation a "Single seals" button sits right of the body scheme: it opens a page with all twelve seals, what each gives on LMB, its price, duration and cooldown (with your mastery). Pressed again, it closes; it and the stance page (click on the scheme) never open over each other. In the seal wheel, a seal pointed at for a moment shows two lines below the wheel: what it gives on LMB and on RMB (switch in the screen settings).
- Element wheel: a tenth locked fusion, Swift (wind + lightning), between wind and lightning; dust moved a little to make room.
- A Genin can fold one rank C technique with a single Tiger right before it: Tiger, then the technique's seals while its boost still waits (10 s). Control at least Genin and the technique's element open; price and misfire as usual; the Tiger boost is spent, one technique per Tiger. Not for rank B and higher, not for the Academy, no exceptions for genomes. A Genin who lacks control for a rank C technique is told about the Tiger.
- Chidori is folded with 11 seals: Ox, Hare, Monkey, Dragon, Rat, Bird, Ox, Snake, Dog, Tiger, Monkey, with lightning chosen; pour chakra and the lightning sits in your hand, strike with LMB as before. RMB on Monkey with an empty hand is now the Rasengan's only (with lightning it only charges the palm). Unknown without the scroll; characters who already learned the Chidori keep it. Control grows from the folded seals by the general rule. The technique list squeezes a long chain to fit the sheet, the scroll description puts the seals on two lines.
- New technique: Henge, Transformation (Dog, Boar, Ram; rank E, no control threshold, mastered in 20). 10 to 30 chakra give a form for 60 to 180 seconds: the creature under your crosshair if you have killed that kind, otherwise the form chosen in the technique list (no bosses). Looks only: your hitbox, camera, health and strike stay your own. Mobs do not pick you as a target. Your own hit, damage taken, another technique, the dispel key, death, logging out or changing dimension end it; smoke at the start and end, like clones; everyone sees the form. A creature that cannot be drawn shows the normal player and one line in the log. The technique list shows the Transformation as soon as the scroll is read, with small models of every creature you have killed: click one to choose it (kept after logout and death), the mouse wheel scrolls the strip.
- Animations: a new fight stance with raised fists, punches and steps in a series, a guard, a strike taken; walking in a fight is a step and a held stance between steps. Hands folding seals are drawn from the model's own cubes (setting "Hands in seals": Silhouette by default, or Drawing); in first person they sit below the crosshair. A senbon held in the teeth is one thin needle from the right corner of the mouth, like a toothpick; the ordinary kunai in the teeth is unchanged.
- Running and dashes: the arms go straight back at shoulder height (a bit lower on a light run, a bit higher on a fast one), the back is straighter and the body leans less, also at full speed. Dashes and leaps from the ground and in the air keep the arms the same way; a dash backwards lies on its back. Speed and dash length are unchanged; running in a tailed beast cloak is unchanged.

### Русский

- Значки движений справа от прицела: по строке на каждое движение, которое сработает, если нажать его клавишу прямо сейчас, — отскок от моба (пробел), зацеп или подтягивание (Shift), прыжок к подсвеченному месту (Shift + пробел, пока зажат Shift), прыжок со стены (пробел), подкат (Shift на бегу), перекат (Shift перед самым приземлением), удар с налёта (ЛКМ по подсвеченному врагу); значок художника 12×12 и клавиша рядом той же плотности («Shift + Space»; имя клавиши с тенью в точку, чтобы читалось на снегу). Спрашивают те же проверки, что и сами движения, поэтому подсказка и движение не расходятся. У рывков есть кресты, у отскока в темпе — виньетка, им значки не нужны. Заменяют бледную подсказку Shift (двух подписей разом нет). Включено по умолчанию, выключатель: Экран → «Движения у прицела».
- Основа упражнений на контроль (листик на лбу, дерево, вода), пока только сервер: как ими управлять, ещё не решено, поэтому клавиш и вида нет. Держишь поток чакры у нужного уровня, а он медленно гуляет; пока правда ведёшь поток (сдвигал его за последние 3 секунды) и держишься близко, контроль и объём инь растут на 0,0002 в секунду, после 10 секунд подряд без ошибки — в 1,5 раза быстрее. Ушёл далеко на секунду — упражнение срывается. Поток, который не двигают, ничего не даёт. Пока идёт упражнение, вода, снег и стены не прибавляют контроля и объёма сверху (ловкость от них как была). Нужный уровень гуляет медленнее всего на листике (с Академии, самое лёгкое), быстрее на дереве, быстрее всего на воде. Чакру упражнение не тратит. Настройки сервера: drillGrowth, drillClean и пороги drillCleanError (0,12), drillFail (0,35), drillFailSeconds (1), drillIdle (3), drillCleanAfter (10). Генин → Чунин: около 12 минут чисто, около 19 с ошибкой раз в 8 секунд.
- С геномом «Третья стихия» листик чакры называет и открывает первую стихию сразу, с Академии, без контроля Чунина; подсказка листика говорит об этом, а не о Чунине. У остальных порог прежний. Вторая стихия (Джонин), третья (Санин) и их 30 попыток не менялись.
- Основа четвёртой стихии, пока только сервер: слияние двух из трёх открытых стихий, только с геномом «Третья стихия» (лава = огонь + земля, лёд = вода + ветер, дерево = вода + земля, буря = молния + вода; список легко расширить). Подходит несколько — игрок выбирает одну, один раз. Выбор сохраняется, переживает смерть и уходит клиенту, но нигде не показан и пока ничего не даёт; выбрать сейчас может только оператор: /chakrajutsu fusion <игрок> [choose <слияние>]. В старых сохранениях его просто нет.
- Торт, поставленный блоком, теперь восстанавливает чакру: каждый кусок даёт столько же, сколько обычная еда с той же сытостью (2, как печенье). Торт со свечой тоже.
- Упражнения на контроль можно делать: листва в руке, колесо, ПКМ на Обезьяне (как зарядка куная) — листик прилипает ко лбу, предмет не тратится. Снять: так же второй раз, удар, полученный урон. На земле — листик, на стене со Змеёй — дерево, на воде со Змеёй — вода (Змея держит без своего расхода). С листиком R ведёт только поток упражнения: зажата — растёт, отпущена — падает; стойку не заряжает. Поток тратит чакру (полного запаса новичка хватает примерно на 3 минуты); кончилась чакра или сорвал — листик падает. Просто стоять с листиком — 15% роста, без срыва. Шкал и цифр нет: слабо — листик дрожит и сползает, сильно — края рвутся; на стене соскальзываешь или блок трещит и отталкивает; на воде проседаешь или брызги и подбрасывает. Листик из той листвы, что была в руке, его видят и другие. Вода и стены больше не растят объём чакры напрямую; стоя на них, контроль растёт на 15% от роста в движении. Новые настройки сервера: drillCost, drillIdleShare, surfaceStandShare.
- У техник ранги E, D, C, B, A, S (осечка на первом применении 10% × ранг). Буква — на иконке свитка в инвентаре и на панели, в его описании, в списке техник, в дневнике и у развёрнутого свитка в колесе. У каждой техники порог контроля: ниже техника не получается совсем (печать концентрации не прибавляется), подсказка вроде «нужен Чунин»; это же пишет описание свитка. Клон и Подмена E; Мерцание D (контроль 0,05); Туман D, Порыв, Огненный шар, Удар молнии C (Чунин); Стена, Теневой клон, Огненное уничтожение, Водяной дракон B (Чунин); Чидори A (Джонин); Расенган A (Санин, с теневым клоном Джонин). Контроль растёт от сложенных печатей (0,0004 × ранг × печати; пропущенные не считаются). Объём чакры растёт от всей потраченной чакры, инь и ян (возврат вычитается, не больше одного полного запаса за 5 минут); прежний рост от техник, тренировки свитком и цикла истощения убран. Свиток первые 3 удачных раза ведёт печать за печатью, потом печати мигают по порядку при открытии колеса, потом показывает только, сколько каких; на четверти N сворачивается сам, развёрнутый снова не растит ничего. Без свитка до четверти N владение растёт вдвое медленнее. Геном «Интеллект» осваивает техники в 1,5 раза быстрее (огненный шар за 22 вместо 32). Все числа — настройки сервера (jutsuRanks и рядом).
- Техники без цепочки печатей тоже растят контроль: теневой клон считается за 1 печать (Крест), Расенган за 3 (настройки сервера рядом с jutsuRanks). Мерцание двойным нажатием подчиняется тому же порогу контроля (0,05), что и с печатями; ниже ничего не происходит, а подсказка советует тренировать контроль чакры. Обычные рывки движения это не затрагивает. Мерцание без печатей контроль не растит.
- Колесо стихий (Alt): выбранную стихию видно сразу: она крупнее, с белой шестиугольной рамкой и свечением своего цвета; остальные открытые меньше и тусклее, закрытые ещё тусклее и с замком. Когда колесо закрыто, шестиугольник выбранной стихии стоит над схемой тела, левее значков одиночных печатей (для обычной чакры ничего). В данных слияний теперь девять: лава, лёд, дерево, буря, пар, жар, взрыв, магнетизм и пыль (из трёх стихий, пока только картинка); все заперты. Значки у прицела меньше без перерисовки: точка рисунка 12×12 при масштабе интерфейса N занимает N−1 пикселей экрана и стоит на целом пикселе; значок мыши и шаг строк подстроены.
- Колесо стихий: внешний круг со всеми девятью слияниями (заперты, видны всем); если повести мышь дальше пяти стихий, слияние подсвечивается и показывает название с «позже», выбор при этом не меняется. От каждого слияния тонкие линии идут к стихиям, из которых оно складывается (у пыли к трём), а золотые стрелки между пятью стихиями показывают, какая какую побеждает (то же правило, что в бою: огонь, ветер, молния, земля, вода, огонь). У линий, стрелок и значка стихии свои выключатели в настройках экрана. Если окно мало, колесо уменьшается целиком.
- Колесо стихий: у закрытой стихии замок теперь в углу, как у слияний, и сама она чуть ярче, иероглиф читается; названия постоянно видны только у открытых стихий, у закрытой — при наведении. Настройки экрана: список выключателей прокручивается колесом мыши (раньше уходил за лист), у трёх новых выключателей короткие названия.
- Новые числа одиночных печатей (чакра · секунды · откат): Крыса 3 · 6 · 25, Бык 5 · 4 · 20, Тигр 4 · откат 4 (усиление ждёт прыжка 10 с), Заяц 2 · 8 · 20, Дракон 5 · 15 · 35, Змея 4 · 12 · 25, Лошадь 3 · 10 · 25, Баран без чакры · 5 · 30 (пока стоишь, возвращает 4% запаса инь в секунду), Птица 3 · 5 · 20, Собака 4 · 2,5 · 15, Кабан 5 · откат 8. Если в файле настроек сервера ещё старые значения по умолчанию, при загрузке они один раз заменяются новыми (ключ soloDefaultsVersion); изменённые вручную остаются. В медитации справа от схемы тела кнопка «Одиночные печати»: открывает страницу со всеми двенадцатью печатями, что даёт каждая по ЛКМ, цена, время действия и откат (с учётом владения). Нажал ещё раз — закрылась; она и страница стойки (клик по схеме) не открываются друг поверх друга. В колесе печатей, если задержать курсор на печати, под колесом две строки: что она даёт по ЛКМ и по ПКМ (выключатель в настройках экрана).
- Колесо стихий: десятое запертое слияние, Скорость (ветер + молния), между ветром и молнией; пыль чуть сдвинута.
- Генин может сложить одну технику ранга C, если прямо перед ней сложил одиночного Тигра: Тигр, потом печати техники, пока ждёт его усиление (10 с). Нужны контроль не ниже Генина и открытая стихия техники; цена и осечка обычные; усиление Тигра тратится, одна техника на одного Тигра. Ранг B и выше — нет, Академия — нет, исключений для геномов нет. Генину, которому не хватает контроля на технику ранга C, подсказка говорит про Тигра.
- Чидори складывается 11 печатями: Бык, Заяц, Обезьяна, Дракон, Крыса, Птица, Бык, Змея, Собака, Тигр, Обезьяна, при выбранной молнии; влил чакру — молния в руке, удар ЛКМ, как раньше. ПКМ на Обезьяне с пустой рукой теперь только Расенгану (с молнией — просто заряд ладони). Без свитка не складывается; кто уже выучил Чидори, его сохраняет. Контроль растёт от сложенных печатей по общему правилу. В списке техник длинная цепочка сжимается, чтобы уместиться в лист, в описании свитка печати идут двумя строками.
- Новая техника: Хенге, Превращение (Собака, Кабан, Баран; ранг E, без порога контроля, освоение за 20). От 10 до 30 чакры — облик на 60–180 секунд: существо под прицелом, если ты убивал таких, иначе облик, выбранный в списке техник (боссов нет). Только вид: хитбокс, камера, здоровье и удар остаются твоими. Мобы не выбирают тебя целью. Снимают облик свой удар, полученный урон, другая техника, клавиша рассеивания, смерть, выход и смена мира; в начале и в конце дым, как у клонов; облик видят все. Существо, которое не рисуется, заменяется обычным игроком и одной строкой в логе. В списке техник Превращение видно сразу после свитка, с маленькими моделями всех убитых существ: клик выбирает облик (запоминается после выхода и смерти), колесо мыши листает полосу.
- Анимации: новая стойка боя с поднятыми кулаками, удары и шаги в серии, защита, пропущенный удар; ходьба в бою — шаг и стойка между шагами. Руки в печатях рисуются кубиками самой модели (настройка «Руки в печатях»: по умолчанию «Силуэт», можно «Рисунок»); от первого лица они ниже прицела. Сенбон в зубах — одна тонкая игла из правого уголка рта, как зубочистка; обычный кунай в зубах прежний.
- Бег и рывки: руки прямые назад на высоте плеч (на лёгком беге чуть ниже, на быстром чуть выше), спина ровнее, наклон корпуса меньше, и на полной скорости тоже. Рывки и прыжки с земли и в воздухе держат руки так же; рывок спиной вперёд — лёжа на спине. Скорость и длина рывков прежние; бег под покровом хвостатого не менялся.

### Что проверить

- Ранги: на свитках в инвентаре и на панели буква ранга в углу, не на числе предметов; Генин не складывает огненный шар, подсказка «нужен Чунин (или одиночный Тигр перед техникой)»; одиночный Тигр, потом печати огненного шара — получилось один раз, второй без Тигра — нет.
- Рост: Генин складывает печати — контроль растёт заметно медленно, без шкал; свиток первые 3 раза ведёт по печатям, потом мигает, на четверти N сворачивается.
- Одиночные печати: в медитации кнопка «Одиночные печати» справа от схемы тела; открыть, закрыть, открыть стойку (клик по схеме) — друг поверх друга не встают; числа совпадают с тем, что делают печати. Старый мир с прежним файлом настроек сервера — новые числа сами, изменённые руками остались.
- Колесо печатей: задержать курсор на печати — у верхнего края две строки ЛКМ / ПКМ, не закрывают кольцо Креста; выключаются в «Экране».
- Колесо стихий (Alt): выбранная видна сразу, слияния во внешнем круге заперты (и Скорость между ветром и молнией), линии и стрелки, подписи только у открытых; при масштабе 2, 3, 4 и в маленьком окне круг целиком на экране. Значок стихии над схемой тела.
- Чидори: 11 печатей при молнии — молния в руке, ЛКМ бьёт; ПКМ на Обезьяне с молнией только заряд ладони; список техник и описание свитка вмещают 11 печатей.
- Превращение: убить зомби, корову, паука; посмотреть на живого — облик его, отвернуться — выбранный в списке техник; мобы не нападают; ударить, получить урон, сложить другую технику, нажать рассеивание — облик снят с дымом; второй игрок видит облик; клоны рядом работают; камера и хитбокс прежние.
- Бой: стойка, серия, удар ногой, блок в ноги, сильный пропущенный — новые позы у себя и у противника.
- Бег и рывки: бег на малой, средней и полной скорости сбоку (F5) — руки прямые назад на высоте плеч, спина ровная; рывок с земли, в воздухе, назад и перекат — позы без рывков и провалов; дальность и скорость прежние.
- Бой двух игроков: удар ногой виден у себя и у противника, метка защиты приходит; урон как в 0.9.1.8.
- Персонаж с контролем ниже Чунина: техники рангов C и B не получаются (Генин может одну C после одиночного Тигра), подсказка о нужном уровне.
- Руки в печатях от первого лица в обоих видах настройки: прицел свободен; Кабан и Рисунок могут заходить на панель предметов — сообщите, если мешает.
- «Движения у прицела» (включены сами): рядом с мобом в прыжке справа от прицела значок и пробел, у стены в падении — Shift (прежней подписи Shift рядом нет), на земле со Змеёй и зажатым Shift — Shift пробел, на стене — пробел, на бегу — Shift (подкат), перед приземлением с высоты — Shift (перекат), подсвеченный враг — ЛКМ; нажал — движение произошло. Читается на снегу и ночью, при масштабе интерфейса 2 и 3 не налезает на прицел и полоску удара.

## 0.9.1.8-alpha — six new clone orders, second and third element, sleep and food, yin and yang growth, agility vs speed, camera flip slider / Шесть новых приказов клонам, вторая и третья стихия, сон и еда, рост инь и ян, ловкость и скорость, ползунок камеры

### English

- Hanging by the hands without the Monkey (Shift grab on a wall or under a ceiling) now lasts 1.5 seconds instead of half a second before you slip off. With a charged Monkey nothing changes.
- Landing roll in first person: the camera drops to the slide's eye height and comes back up as you stand, so you can tell you rolled. The camera does not spin; hitbox, speed and length of the roll are unchanged.
- Walking on walls and ceilings is now a control threshold: you need chakra in the Snake as before, and control at the Genin mark. An Academy student lacks it and stands on a wall only while holding the concentration seal; let go of the seal on the wall and your feet slip off. Hanging by the hands (Shift grab) needs no control. Water and snow are unchanged.
- The jump, dash and hop target highlight now shows only the spot you will really land on: the same arc as on the key press is searched once, including a novice's miss. If you would fall short, or the miss takes you off the ledge, nothing is highlighted.
- After 15 to 50 times leaving a wall, a player's body shrank to a dot (invisible) or swelled up: the body rotation piled up a rounding error each time. It now always keeps unit length. On your own screen it sometimes cleared by itself, on other players it stayed until rejoining. Plus a safeguard: a "not a number" body angle no longer hides the model, one line "Body pose got NaN" goes to the log. The camera on a wall no longer freezes while the mouse turns (same shrunken rotation): the frame then follows the face itself. Also, a body on a wall, a ceiling or hanging is no longer culled by its upright hitbox, which could leave the screen before the model itself did.
- The wall jump on Space outside the tempo is removed (it got in the way of ordinary vanilla movement), with and without chakra. Wall bounces stay in the tempo, as before 0.9.1.7; bouncing off enemies, the Shift grab and jumping off a wall you stand on are unchanged. Without chakra a jump next to a wall is exactly vanilla again.
- Great Fireball: while you keep exhaling after the ball has grown, it costs chakra every tick: half of what you poured in, per growth time (server config fireHoldCost, 0 = free as before). Same yin/yang mix and price as pouring; creative is free. When chakra runs out the ball goes out by itself, without fainting. Damage, growth and look are unchanged.
- Chakra growth evened out: yin volume now grows with the same step as control, so up to Sannin both reach each rank after the same number of techniques (from Sannin to God of shinobi volume stays a long climb, server config volumeGodSlow). Control grows half as fast from techniques (0.004 to 0.002 per difficulty), and ten times slower on water, snow and walls; there it grows only while you move, and volume grows along with it. Server configs controlGrowth and volumeGrowth (1 = as described). The volume genome doubles volume growth and halves control growth, as before. What players already have is kept.
- Agility and speed now do different things. Agility: height and length of chakra jumps and dashes, the dive, jump-to-aim and its highlight, the wall kick-off, grab reach and pull, air dashes, edge grip and landing (as before). Speed: running, tempo and its hops, keeping and gaining speed in the air, flicker, the dash at an enemy, and in taijutsu a faster attacker shortens the defence window by up to a quarter (4 speed ranks apart; hold and the kunai slash delay are not shortened, never below 8 ticks; server config duelSpeedWindow, 0 = off). The top flight speed of an ordinary jump comes from agility, in tempo from speed; switching between them fades out smoothly.
- Bodily strength grows four times slower (hit, wound, grab; running on chakra unchanged). Once per character, on the first load with this version, what was gained before is cut to match the new growth: agility and strength as if gained four times slower, control — the part from techniques halved, the part from water and walls divided by ten (then strength is merged with yang as before). Speed, yin volume and arts are not touched; values from 0.999 (set by command) are not touched. The old numbers go to the server log in one line. Server config recountSkills (on).
- The jump highlight (and the ghost crosshair) shows only when a miss is impossible: the worst misses in 8 directions must all land on the same spot (same block or the next one at the same height, within a block of the mark). With low agility and control there is simply no mark; the jump on the key without a mark works as before, and the miss itself stays.
- Earth in body points: in the hand (Monkey) you dig faster — from +30% to +100% by how full the point is, with any tool or bare hand (what drops still depends on the tool); the point spends natureUpkeep while you actually dig. In the shield (Dog) the same damage costs 25% less chakra; a stronger element still passes 30%. Server configs natureDig and natureEarthShield.
- Mod menu, View: "Camera flip speed" slider, 25–300% in 5% steps (100% = as before, a quarter of a second). It changes how fast your camera and your own body turn onto, off and between walls and the ceiling; other players on screen and the movement itself are unchanged.
- Shadow clone order wheel (H) now has eight orders. New ones: **Decoy** (one clone goes at the target head-on and draws it, the rest wait behind it and strike together once it is busy), **Toss** (a clone next to you throws you up when you jump; in the air it leaps to you and pushes you along your view instead of your first dash — the clone pays with its chakra, your dash and chakra are kept), **Wedge** (a V ahead of you with a gap in your line of sight; the nearest strike your target first), **Chain** (a line across your view on both sides; they stop whoever tries to pass and chase no further than about 5 blocks), **Scatter** (6–8 blocks apart around you; each takes its own nearest enemy), **Ambush** (they hide behind cover out of the enemy's sight, crouch and wait; all strike together when an enemy comes within about 4 blocks, you strike or one of them is hit, then hide again). Spots inside walls, over drops, in water or lava are moved to the nearest safe one. Each order has a server switch (cloneDecoy, cloneToss, cloneWedge, cloneChain, cloneScatter, cloneAmbush). Toss has a placeholder pose for now.
- Seal skipping: the last **three** seals of a technique are now always folded (was two); the first ones can still be skipped. Techniques of three seals or fewer are folded whole. The wheel hint follows the same rule. Example: Great Fireball from Boar → Horse → Tiger works with the skipped seals conducted and enough control; Horse → Tiger alone does not.
- Bodily strength and yang chakra are now one stat, "Bodily strength (yang)": the stronger the body, the bigger the red (yang) reserve, always at the same rank. It grows from melee hits, wounds taken in a fight, grabs and running on chakra (server config bodyRun); damage outside a fight (cactus, falls, lava) no longer grows it. The Body genome speeds up the whole stat. Old characters keep the higher of the two: strength is raised to match the old yang, nothing goes down, and the current reserve keeps its share. The journal shows one line; on the meditation screen the lines read "Yin volume" and "Yang volume" for now. The yangRun, yangHit and yangHurt settings are gone.
- The "exhaustion, then recovery" cycle that grows yin volume by 4% now really triggers: running out of yang (chakra can no longer be gathered because the yang reached its reserve) counts as exhaustion too, and then both halves must recover to 90%. Before, with equal yin and yang, yin never dropped below 10% and the cycle almost never worked. A cycle finished less than 5 minutes after the last one no longer burns: it waits and counts once the 5 minutes pass. Still at most once per 5 minutes, still +4%.
- Sleep and food restore both energies. Asleep, yin and yang each recover 0.25% of their maximum per tick at any hunger (yin never slower than before); a night slept through fills both. Eating gives yang 2.5% and yin 0.625% of their maximum per point of the food's nutrition: a steak +20% yang and +5% yin, bread +12.5% and about +3%. It counts the food itself, not how much fit into the hunger bar, so a golden apple at full hunger counts too; potions and milk give nothing. The slow yang recovery from a full hunger bar stays. Server configs sleepRegen, foodYang, foodYin. Recovery by sleep and food completes the exhaustion cycle like any other; skipping the night does not skip its 5-minute pause.
- Agility grows four times slower (jumps, grabs, wall jumps, rolls, water and walls, the speed strike); speed from tempo hops grows four times slower too; running, flicker and the obstacle course are unchanged. Server configs agilityGrowth and speedGrowth (1 = as described). What players already have is kept.
- Chakra paper recipe: paper + 1 chakra steel ingot (not the forged one) → 4 chakra papers, shapeless. It unlocks in the recipe book once you have the ingot.
- Elements: everyone can have two. Your own still shows on the chakra paper from Chunin control. From Jonin control, Shift + right-click with the paper picks a closed element to train, and holding right-click (2 s) is one attempt: it costs 15% of your full chakra (with too little chakra it does not count). 30 successful attempts open it; progress is shown in words only, each element keeps its own count, death does not reset it; the paper is used up only on the last attempt. The genome formerly called "Second nature" is now **Third nature** and works: it lets you train a third base element the same way from Sannin control (fused elements come later). Without it, after two elements the paper says your body will take no more. Elements opened by command stay open. Server configs secondNatureRank, secondNatureTries, thirdNatureRank, thirdNatureTries.
- Animations: a new fight stance with raised fists, punches and steps in a series, a guard, a strike taken; walking in a fight is a step and a held stance between steps. Hands folding seals are drawn from the model's own cubes (setting "Hands in seals": Silhouette by default, or Drawing); in first person they sit below the crosshair. A senbon held in the teeth is one thin needle from the right corner of the mouth, like a toothpick; the ordinary kunai in the teeth is unchanged.

### Русский

- Вис на руках без Обезьяны (зацеп на Shift за стену или под потолком) теперь держится полторы секунды вместо полсекунды, потом соскальзываешь. С заряженной Обезьяной всё как было.
- Кувырок при приземлении от первого лица: камера опускается до высоты подката и поднимается, когда встаёшь, — видно, что кувыркнулся. Камера не вращается; хитбокс, скорость и длина переката прежние.
- Ходьба по стенам и потолку — теперь порог контроля: нужна чакра в Змее, как раньше, и контроль на метке Генина. У Академии его не хватает — на стене стоишь, только держа печать концентрации; отпустил печать на стене — ступни соскальзывают. Вис на руках (зацеп на Shift) контроля не требует. Вода и снег без изменений.
- Подсветка цели прыжка, рывка и отскока светит только то место, куда ты правда встанешь: для цели один раз ищется та же дуга, что при нажатии, и учитывается промах новичка. Не долетишь или промах уведёт с опоры — подсветки нет.
- После 15–50 сходов со стены тело игрока сжималось в точку (становилось невидимым) или раздувалось: поворот тела на каждом сходе копил ошибку округления. Теперь он всегда нормальной длины. У себя это иногда само проходило, у других игроков держалось до перезахода. Плюс страховка: «не число» в угле тела больше не прячет модель, в лог пишется одна строка «Body pose got NaN». На стене больше не застывает камера, когда мышь крутится (то же сжатие поворота): кадр тогда строится по самой грани. Кроме того, тело на стене, потолке и в висе больше не отсекается по отвесному хитбоксу: раньше оно могло пропадать, когда коробка уходила за край экрана раньше самой модели.
- Отскок от блоков по пробелу вне темпа убран (мешал в обычной ванилле), и с чакрой, и без. Отскоки от стены остаются в темпе, как до 0.9.1.7; отскок от противника, зацеп на Shift и прыжок со стены, на которой стоишь, без изменений. Без чакры прыжок у стены снова точно ванильный.
- Огненный шар: пока продолжаешь выдувать после того, как шар вырос, он тратит чакру каждый тик — половину влитого за время роста (настройка сервера fireHoldCost, 0 — бесплатно, как раньше). Та же смесь инь и ян и та же цена, что при вливании; в творческом режиме бесплатно. Кончилась чакра — шар гаснет сам, без обморока. Урон, рост и вид прежние.
- Рост чакры выровнен: объём инь растёт тем же шагом, что контроль, поэтому до Санина оба доходят до каждого ранга за одно и то же число техник (от Санина к Богу шиноби объём остаётся долгим, настройка сервера volumeGodSlow). Контроль от техник растёт вдвое медленнее (0,004 → 0,002 на единицу сложности), по воде, снегу и стенам — в десять раз медленнее и только в движении, и объём растёт там вместе с ним. Настройки сервера controlGrowth и volumeGrowth (1 — как описано). Геном «Объём» по-прежнему вдвое ускоряет объём и вдвое замедляет контроль. Уже набранное у игроков сохраняется.
- Ловкость и скорость теперь отвечают за разное. Ловкость: высота и дальность прыжков и рывков на чакре, рывок вниз, прыжок к прицелу и его подсветка, отрыв от стены, дальность и тяга зацепа, рывки в воздухе, край и приземление (как и раньше). Скорость: бег, темп и его отскоки, набор и сохранение скорости в воздухе, мерцание, рывок к врагу, а в тайдзюцу более быстрый нападающий сокращает окно защиты до четверти (при разнице в 4 ранга скорости; удержание и задержка разреза кунаем не сокращаются, не меньше 8 тиков; настройка сервера duelSpeedWindow, 0 — выключено). Предел скорости полёта в обычном прыжке — от ловкости, в темпе — от скорости; при переходе он меняется плавно.
- Телесная сила растёт вчетверо медленнее (удар, рана, зацеп; бег на чакре как был). Один раз на персонажа, при первой загрузке этой версией, набранное раньше срезается под новую скорость: ловкость и сила — как если бы шли вчетверо медленнее, контроль — часть от техник пополам, часть от воды и стен в десять раз (потом сила сливается с ян, как описано выше). Скорость, объём инь и искусства не трогаются; значения от 0,999 (выставлены командой) тоже. Старые числа пишутся одной строкой в лог сервера. Настройка сервера recountSkills (включена).
- Подсветка прыжка (и призрачное перекрестье) появляется, только если промаха быть не может: худшие промахи в 8 сторон должны встать туда же (тот же блок или соседний на той же высоте, не дальше блока от метки). При низкой ловкости и контроле метки просто нет; прыжок по клавише без метки работает как раньше, сам промах остаётся.
- Земля в точках тела: в руке (Обезьяна) копаешь быстрее — от +30% до +100% по заряду точки, любым инструментом и пустой рукой (что выпадет, по-прежнему решает инструмент); пока копаешь, точка тратит natureUpkeep. В щите (Собака) тот же урон стоит на 25% меньше чакры; более сильная стихия по-прежнему проходит на 30%. Настройки сервера natureDig и natureEarthShield.
- Меню мода, «Экран»: ползунок «Скорость переворота камеры», 25–300% с шагом 5% (100% — как раньше, четверть секунды). Меняет, как быстро твоя камера и твоё тело поворачиваются при переходе на стену, со стены, на потолок и между стенами; другие игроки на экране и само движение не меняются.
- Колесо приказов теневым клонам (H) — теперь восемь приказов. Новые: **Приманка** (один клон идёт на цель в лоб и отвлекает её, остальные ждут за её спиной и бьют все разом, когда она занята), **Подброс** (клон рядом подкидывает тебя при прыжке; в воздухе вместо первого рывка подпрыгивает к тебе и толкает по взгляду — платит чакрой клон, твои рывок и чакра целы), **Клин** (углом впереди тебя, по центру взгляда просвет; твою цель первыми бьют ближние к ней), **Цепь** (линия по обе стороны от тебя поперёк взгляда; перехватывают тех, кто идёт мимо, дальше ~5 блоков не гонятся), **Врассыпную** (в 6–8 блоках друг от друга вокруг тебя; каждый берёт свою ближайшую цель), **Засада** (прячутся за укрытиями вне взгляда врага, приседают и ждут; нападают все вместе, когда враг подошёл на ~4 блока, ты ударил или задели кого-то из них, потом снова прячутся). Места в стене, над обрывом, в воде и лаве заменяются ближайшим безопасным. У каждого приказа выключатель в настройках сервера (cloneDecoy, cloneToss, cloneWedge, cloneChain, cloneScatter, cloneAmbush). У подброса пока временная поза.
- Пропуск печатей: теперь всегда складываются **три** последние печати техники (было две), первые по-прежнему можно пропускать. Техники из трёх печатей и меньше складываются целиком. Подсказка колеса — по тому же правилу. Пример: огненный шар с Кабан → Лошадь → Тигр получается, если пропущенные печати проведены и хватает контроля; одни Лошадь → Тигр — нет.
- Телесная сила и ян-чакра теперь один показатель — «Телесная сила (ян)»: чем крепче тело, тем больше красный запас (ян), ранг у них всегда один. Растёт от ударов вблизи, ран в драке, зацепа и бега на чакре (настройка сервера bodyRun); урон не в драке (кактус, падение, лава) его больше не растит. Геном «Тело» ускоряет весь показатель. У старых персонажей берётся большее из двух: сила поднимается до прежнего ян, ничего не уменьшается, текущий запас сохраняет свою долю. В дневнике одна строка, в медитации пока подписи «Объём инь» и «Объём ян». Настроек yangRun, yangHit и yangHurt больше нет.
- Цикл «истощение → восстановление», который растит объём инь на 4%, теперь правда срабатывает: истощением считается и то, что кончился ян (чакру больше не собрать, потому что ян дошёл до резерва), и тогда до 90% должны восстановиться обе половины. Раньше при равных инь и ян инь не опускалась ниже 10%, и цикл почти никогда не засчитывался. Цикл, законченный раньше 5 минут после прошлого, больше не сгорает: он ждёт и засчитывается, когда 5 минут пройдут. По-прежнему не чаще раза в 5 минут и +4%.
- Сон и еда восстанавливают обе энергии. Во сне инь и ян восстанавливаются по 0,25% своего максимума за тик при любой сытости (инь не медленнее, чем было); проспал ночь — обе до полного. Еда даёт ян 2,5% и инь 0,625% максимума за единицу питательности: стейк +20% ян и +5% инь, хлеб +12,5% и около +3%. Считается сама еда, а не то, сколько влезло в шкалу сытости, поэтому золотое яблоко при полной сытости тоже даёт; зелья и молоко ничего. Медленное восстановление ян от сытости осталось. Настройки сервера sleepRegen, foodYang, foodYin. Восстановление сном и едой засчитывается в цикл истощения, как любое другое; пропуск ночи его 5-минутный перерыв не проматывает.
- Ловкость растёт вчетверо медленнее (прыжки, зацепы, прыжки со стены, кувырки, вода и стены, скоростной удар); скорость от отскоков в темпе — тоже вчетверо медленнее; бег, мерцание и полоса препятствий без изменений. Настройки сервера agilityGrowth и speedGrowth (1 — как описано). Уже набранное у игроков сохраняется.
- Рецепт листика чакры: бумага + 1 слиток чакростали (не кованой) → 4 листика, в любом порядке. Открывается в книге рецептов, когда получил слиток.
- Стихии: две доступны всем. Свою по-прежнему показывает листик чакры с контролем Чунина. С контролем Джонина Shift + ПКМ листиком выбирает закрытую стихию для тренировки, а удержание ПКМ (2 с) — одна попытка: стоит 15% полного запаса чакры (если чакры мало — не засчитывается). 30 удачных попыток открывают её; ход виден только словами, у каждой стихии свой счёт, смерть его не сбрасывает; лист тратится только на последней попытке. Геном, который назывался «Вторая стихия», теперь **«Третья стихия»** и работает: позволяет так же натренировать третью базовую стихию с контролем Санина (смешанные стихии — позже). Без него после двух стихий листик пишет, что больше тело не примет. Открытое командой не закрывается. Настройки сервера secondNatureRank, secondNatureTries, thirdNatureRank, thirdNatureTries.

### Что проверить

- Без Обезьяны: зацеп за стену и под потолком держится примерно 1,5 с; с Обезьяной висишь, пока есть заряд.
- Кувырок от первого лица: камера плавно вниз и обратно, без рывка при переходе в подкат, бег или прыжок; под низким потолком не заходит в блок; от третьего лица и на F6 как раньше.
- Стены: Академия без печати не встаёт (подсказка «Не хватает контроля»), с печатью встаёт, отпустил на стене — соскальзывает; Генин без печати ходит; пустая Змея не держит никого; потолок так же.
- Прыжок с земли, идя в стену лицом и под углом: не ниже такого же прыжка без стены.
- Тело на стене и потолке: и своё, и у друга не пропадает и не уменьшается после многих заходов; мышь всегда крутит камеру.
- Ползунок «Скорость переворота камеры» (Экран): 25% — медленно, 300% — почти сразу; куда прилип и куда прыгнул со стены, не меняется.
- Огненный шар: пока держишь, тратит чакру; кончилась — гаснет.
- Объём инь растёт вместе с контролем; сила и ян — одна строка «Телесная сила (ян)» в дневнике, в медитации «Объём инь» и «Объём ян».
- Истощился (инь или ян сверх резерва) → восстановился до 90% → объём вырос; второй раз раньше 5 минут ждёт.
- Сон восстанавливает инь и ян, ночь до утра — до полного; стейк даёт ян заметно, инь немного.
- Срез при первом входе: ловкость, контроль, сила ниже, чем были; второй вход ничего не режет; объём инь тот же. Старые числа — в логе сервера.
- Ловкость — прыжки, рывки, зацеп; скорость — бег, темп, окно защиты в тайдзюцу. Потолки не выше 0.9.1.7.
- Подсветка прыжка горит только там, куда точно попадёшь; без неё прыжок по клавише как раньше.
- Земля: в руке копаешь быстрее, щит с землёй дешевле.
- Колесо клонов (H): восемь приказов, подписи не налезают на сердца; Приманка, Подброс (прыжок и рывок в воздухе), Клин, Цепь, Рассредоточиться, Засада.
- Печати: три последние всегда обязательны; огненный шар Кабан → Лошадь → Тигр работает на нужном ранге, Лошадь → Тигр — нет.
- Листик: крафт из бумаги и слитка чакростали (4 шт.); с Джонина Shift + ПКМ выбирает вторую стихию, ПКМ — попытка, 30 удачных; с геномом «Третья стихия» — третья с Санина.

## 0.9.1.7-alpha — taijutsu you can read, kunai volley on held LMB, Itachi's throw, training target, chakra leaf, Great Fireball, new animations / Тайдзюцу, которое видно, пачка кунаев на удержание ЛКМ, бросок Итачи, мишень, листик чакры, огненный шар, новые анимации

### English
- Great Fireball: pixel fire instead of particles. In first person the flows spread from the crosshair, others see it come from the mouth; sparks no longer drift up. Damage unchanged.
- Kunai: a click in the stance throws one (it leaves when you release the button). Hold LMB to gather a volley: kunai appear between the fingers one by one and the window shows exactly where each will fly; release to throw, even straight at the enemy. Shift is only the aim lock now, no crouching for a volley.
- The aim lock no longer drops when the target is far from where you look.
- Single-throw crosshair: only the corners of the real spread. On F6 the crosshair looks like the vanilla one.
- Itachi's throw: jump with locked targets around you and the kunai go in waves, first at those in front, then to the sides and behind, with a short pause between waves. With chakra in the eyes you can lock targets behind walls; the training target has chakra for this. Order and pause in the server config. Animation: a flip in the jump, waves thrown from a twist with kunai between the fingers (three per hand), landing on one hand.
- Training target (from the Itachi scene): on a wall like a dartboard, on legs on the floor at a slight angle, under the ceiling and in corners (the angle changes a little). A standing one turns by 45° to any side. Hint in the item tooltip.
- Dispensers shoot kunai and shuriken.
- Jumping into a wall no longer cuts the run short: you slide along it in tempo too.
- Old wall kick is back, without a stance: jump in the air touching a wall. With chakra in the legs it is as before (strength, cost of a leg portion, no limit). Without chakra it is free and weak, like a vanilla jump, and works off the same wall once until you touch the ground or another wall.
- Chakra leaf: your element is hidden until a leaf shows it. Channel chakra into the leaf (a little chakra): it burns, gets cut, crumples, gets wet or crumbles, and the hand moves with it; the reaction stays visible for two seconds. A closed element in the wheel says the leaf will show it. Rank to get the leaf in the server config (Chunin).
- Taijutsu: the opponent sees where you look on their body (your head follows the point); the swing starts on the press and grows while you hold (a strong one trembles, a line twists the body and lifts the leg, with a blade its own pose); defend raises a block on any press, at the point you look; an empty block drops the arms for 0.4 s. The training dummy looks, swings and blocks the same way.
- Animator: dashes turn the body along the flight, back flip when dashing backwards in the air, the second and fifth air dash spin along the flight; no air run after the first dash; straight hands while falling; run lean reaches its limit only at real top speed; landing on the run springs, a deep squat only on a hard stop or fall; animations on walls (run, push, grab, one-hand hang, climb, hang under a block); Kurama's run on 1–4 tails and walk on 4; jumps, dashes and falls under a 1–4 or 6 tail cloak show the beast; walking on six tails; slide (lies on the ground with the head turned aside, keeps the pose under a low ceiling) and a jump out of it.
- Chakra: new look of four tails (solid tails and ears, ragged red smoke along tails and body); cloaks no longer bob while walking; meditation chakra scraps more see-through; the chakra glove in hand stays on the wrist; Bird and dojutsu dots and outlines follow bent elbows, knees and wrists.
### Русский
- Огненный шар: пиксельный огонь вместо частиц. От первого лица потоки расходятся от прицела, другие видят его ото рта; искры больше не сносит вверх. Урон прежний.
- Кунаи: клик в стойке — один кунай (улетает, когда отпускаешь кнопку). Зажал ЛКМ — набираешь пачку: кунаи по одному появляются между пальцами, окно показывает точно, куда полетит каждый; отпустил — бросил, хоть прямо во врага. Shift теперь только сведение, приседать ради пачки не нужно.
- Сведение больше не пропадает, если цель далеко от взгляда.
- Прицел одиночного броска: только уголки настоящего разброса. На F6 крестик как ванильный.
- Бросок Итачи: подпрыгни со сведёнными вокруг целями — кунаи летят волнами, сначала в тех, кто перед тобой, потом по сторонам и сзади, с паузой между волнами. С чакрой в глазах сводиться можно и на тех, кто за стеной; у мишени для этого есть чакра. Порядок и пауза в конфиге сервера. Анимация: переворот в прыжке, волны из скрутки с кунаями между пальцами (по три в руке), приземление на руку.
- Тренировочная мишень (из сцены с Итачи): на стену, как дартс; на ножках на пол под небольшим углом; под потолок и в углы (угол немного меняется). Стоящую можно повернуть на 45° в любую сторону. Подсказка в описании предмета.
- Раздатчики стреляют кунаями и сюрикенами.
- Прыжок в стену больше не обрывает бег: скольжение по стене работает и в темпе.
- Вернулся старый отскок от стены, без стойки: прыжок в воздухе, касаясь стены. С чакрой в ногах — как раньше (сила, расход порции ног, без ограничения). Без чакры — бесплатно и слабо, как ванильный прыжок, и от одной стены один раз, пока не коснёшься земли или другой стены.
- Листик чакры: своя стихия скрыта, пока её не покажет листик. Пропусти в него чакру (немного): он горит, режется, мнётся, мокнет или крошится, рука двигается вместе с ним; реакцию видно две секунды. Закрытая стихия в колесе подсказывает, что её покажет листик. С какого ранга выдаётся — в конфиге сервера (Чунин).
- Тайдзюцу: противник видит, куда ты смотришь на его теле (голова поворачивается за точкой); замах начинается с нажатия и растёт, пока держишь (сильный дрожит, линия скручивает корпус и поднимает ногу, с клинком своя поза); защита ставит блок на любое нажатие, туда, куда смотришь; пустой блок опускает руки на 0,4 с. Манекен смотрит, замахивается и блокирует так же.
- От аниматора: рывки разворачивают тело по полёту, назад в воздухе — сальто, второй и пятый рывок в воздухе крутятся вдоль полёта; бега в воздухе после первого рывка нет; в падении кисти прямые; наклон в беге до предела только на настоящей скорости; приземление на бегу пружинит, глубокий присед — только при резкой остановке или падении; анимации на стенах (бег, толчок, зацеп, вис на одной руке, взбирание, вис под блоком); бег Курамы на 1–4 хвостах и ходьба на 4; прыжки, рывки и падения под покровом 1–4 и 6 хвостов показывают зверя; ходьба на шести хвостах; подкат (лежит на земле, голова повёрнута вбок, под низким потолком держит позу) и прыжок из него.
- Чакра: новый вид четырёх хвостов (плотные хвосты и уши, рваный красный дым вдоль хвостов и тела); покров не дёргается при ходьбе; клочья чакры в медитации прозрачнее; перчатка чакры в руке держится за кисть; точки и силуэты Птицы и глаз идут за сгибами локтей, коленей и запястий.

### Что проверить
- Кунаи: клик — один, удержание ЛКМ — пачка с точками в окне; Shift только сведение; сведение держится, когда отвёл взгляд.
- Бросок Итачи: прыжок со сведёнными целями вокруг, волны спереди → по сторонам → сзади; сквозь стену с чакрой в глазах по мишени.
- Мишень: на стену, на пол (прямо и 45°), под потолок, в угол; раздатчик с кунаями и сюрикенами.
- Огненный шар от первого лица, F5 посреди выдоха, присев; глазами второго игрока; под водой и у воды.
- Листик чакры у нового персонажа и у старого; закрытая стихия в колесе.
- Тайдзюцу против манекена и против игрока: взгляд, замах, блок, пустой блок.
- Отскок от стены с чакрой и без; два раза от одной стены без чакры — второй не сработает; шахта из двух стен.
- Бросок Итачи от третьего лица: переворот, волны, приземление посреди броска, обрыв уроном; стойка с кунаем после приземления.
- Подкат и прыжок из него с чакрой и без; ходьба и бег на 6 хвостах.
- Рывки во все стороны с земли и в воздухе, падение, приземление, стены; покров 1–4 и 6 хвостов в прыжке и рывке; FPS рядом с несколькими персонажами в покрове 4 хвостов.
## 0.9.1.6-alpha — shadow clone orders and formations, over-the-shoulder view on F6, kunai crosshair, shuriken stream, projectiles knock each other down, new animations / Приказы и построения теневых клонов, вид из-за плеча на F6, прицел куная, поток сюрикенов, снаряды сбивают друг друга, новые анимации

### English
- Single seals: a press of LMB on a seal closes the wheel at once, at the press. The seal folds by itself and works for any click length, whether you still hold the wheel key or not; the wheel opens again only on a new press of its key. On cooldown, without chakra or on Monkey the wheel closes too, with a clear sign.
- You can see that a single seal worked: a chakra burst on the body and a sound; above the body diagram a round icon of the seal (bright with a melting chakra rim while it lasts, then dim and slowly refilling over the cooldown, a white flash when it is ready). Cannot: the icon shakes red with a dull sound; Monkey says its charge is on RMB. Seals on cooldown are dimmed in the wheel.
- Single Tiger: the dash is twice as fast (the same 6 blocks in 4 ticks), and the next jump or chakra dash within 5 s is 40% stronger (no damage). Numbers in the server config.
- Shadow clone ring: the artist's picture of the seal instead of the 3D hands; it glows softly on hover, flashes on RMB, is dim while the technique is unknown.
- Leg weights are dropped without a key: take them off and throw them out of the inventory (Q over the leggings slot, drag past the window, or take off and throw within 10 s). The B key is gone.
- Meditation: clicking the kunai look arrows no longer ends meditation.
- Asuma's knife: the cutting edge faces down and out in the hand.
- Clouds no longer cover the body chakra cloak; dark katana, scroll and senbon icons fixed.
- Chakra sight reaches further with chakra in the Bird: with a full Bird about 24 blocks for a novice, 56 for a Jonin, 96 for a God of shinobi (70% through walls); it fades only near the edge. Brightness unchanged. The same range counts for players, charged kunai, /dev sense and felt threat.
- Uncharged kunai and shuriken no longer show a chakra dot.
- Several kunai at once fly in a random spread in the field of view, around the enemy under the aim, instead of an even fan; one goes exactly at the aim.
- Shuriken: thrown straight with LMB, no RMB stance needed; a click throws one, held LMB throws a stream (pause in the config). No more shuriken fan. RMB stance and parrying stay.
- Aim lock (Shift) starts only on targets the aim has passed over; sweep the aim over each to lock several.
- Animator: tailed-beast run (1–3, 4 and 6 tails), ninja run, chakra jump, landing and roll; dash from the ground and five air dashes.
- Chakra spots of mobs and players stay visible far away (they no longer shrink to a dot); of 32 spots per frame the nearest are drawn.
- Kunai crosshair: with a kunai or shuriken in hand a dot and a ghost frame of corners as wide as the real spread of the next throw; a volley opens it around the target with pale dots, one per kunai; aim lock pulls it into the target mark. Switch in the Screen settings.
- Shuriken stream loses accuracy: the first flies straight, each next one in a row wider; after a 0.6 s pause straight again.
- Projectiles knock each other out of the air: kunai and shuriken against kunai, shuriken, arrows, bolts and tridents. Both fly apart, fall and can be picked up, and barely hurt after that. A charged kunai knocks a plain projectile away and flies on slightly off course with less charge; two charged both fall. Your own and your clan's projectiles pass each other. Switch and distance in the server config.
- A shuriken hit breaks the seal chain the enemy is weaving: the unfinished chain falls apart, no chakra is spent; a ready technique and charged points stay. Not through a full block, not from your own or your clan; then 1.5 s of protection (config). Kunai do not break seals.
- Over-the-shoulder view on its own key, F6 by default (it is no longer a step of F5); press again to return to the view you had. The aim there is a mark in the world where your eyes really look (block, creature or far away), so punches, building, throws, dashes and techniques go exactly into it; dimmed when a wall hides it from the camera. With a kunai the spread frame stands in the same point. Taijutsu keeps its crosshair.
- Over-the-shoulder camera distance: a slider in the Screen settings, so the cloak tails stay out of the way.
- Meditation ends only with movement keys (step, jump, crouch). Clicks, the mouse wheel, slots, R, H, the kunai look arrows and the body diagram no longer end it; a hit or a push still does.
- Animator: dodges forward and sideways, back flip, dash down that goes head-first at once and turns feet-first smoothly before touching the ground.
- Projectile clash right at the thrower: a kunai thrown back while the enemy's is still in the air now knocks it down even when they meet a step in front of you (before, the enemy's kunai could hit first). A projectile you knocked down no longer hurts you, even if it drops onto you.
- Shadow clone orders: hold H (the dispel-clones key) for an order wheel, a short press still dispels them. The wheel does not stop walking; the mouse picks the order, the mouse wheel picks who gets it (all clones or one - its silhouette in the centre, the clone marked with a ring only for you), release H to give it, RMB cancels. No shadow clones - a hint instead of the wheel. In meditation H dispels as before. Switch in the Screen settings.
- Guard: clones stand in a ring all around you, leaving the line straight ahead free so your aim never lands on your own clone, the first ones step between you and whoever comes at you and intercept them, the ring tightens while you weave seals, and they do not chase far. Switch in the server config.
- Surround: clones stand evenly around the target you looked at when giving the order (or the one you hit last), leaving a gap on your side so they never block your view of it, and strike one by one from different sides; if one drops out the circle re-forms; target gone or far away - back to Guard. Switch in the server config.
### Русский
- Одиночные печати: ЛКМ по печати закрывает колесо сразу, в момент нажатия. Печать складывается сама и срабатывает при любой длине клика, держишь ли клавишу колеса или уже отпустил; колесо откроется снова только новым нажатием клавиши. На откате, без чакры и на Обезьяне колесо тоже закрывается, с понятным знаком.
- Видно, что одиночная печать сработала: вспышка чакры на теле и звук; над схемой тела круглый значок печати (яркий, с тающим ободком чакры, пока действует, потом тусклый и медленно наполняется откатом, белая вспышка — снова готова). Нельзя — значок вздрагивает красным, глухой звук; у Обезьяны подсказка, что её заряд на ПКМ. Печати на откате в колесе притушены.
- Одиночный Тигр: рывок вдвое быстрее (те же 6 блоков за 4 тика), а следующий прыжок или рывок на чакре в течение 5 с на 40% сильнее (без урона). Числа в конфиге сервера.
- Кольцо теневого клона: вместо объёмных рук картинка печати от художника; при наведении мягко светится, при ПКМ вспыхивает, пока техника неизвестна — тусклое.
- Гири сбрасываются без клавиши: сними и выброси из инвентаря (Q над слотом штанов, за окно или снять и выбросить не позже 10 с). Клавиши B больше нет.
- Медитация: клики по стрелкам вида куная больше не выводят из неё.
- Нож Асумы: режущая кромка в руке смотрит вниз и наружу.
- Облака больше не закрывают покров чакры; тёмные значки катан, свитков и сенбонов исправлены.
- Зрение чакры дальше с чакрой в Птице: при полной Птице около 24 блоков у новичка, 56 у Джонина, 96 у Бога шиноби (сквозь стены 70%); тускнеет только у края. Яркость прежняя. Та же дальность для игроков, заряженных кунаев, /dev sense и чутья угрозы.
- У незаряженных кунаев и сюрикенов больше нет точки чакры.
- Несколько кунаев разом летят случайной россыпью в поле зрения, вокруг врага под прицелом, а не ровным веером; один — точно в прицел.
- Сюрикены: бросок прямо на ЛКМ, без стойки ПКМ; клик — один, зажатая ЛКМ — поток (пауза в конфиге). Веера сюрикенов больше нет. Стойка ПКМ и отбивание остаются.
- Сведение (Shift) начинается только на тех, по кому прошёл прицел; несколько целей — провести прицелом по каждой.
- От аниматора: бег хвостатого (1–3, 4 и 6 хвостов), бег ниндзя, прыжок на чакре, приземление и перекат; рывок с земли и пять рывков в воздухе.
- Пятна чакры мобов и игроков видно и вдали (больше не сжимаются в точку); из 32 пятен за кадр рисуются ближайшие.
- Прицел куная: с кунаем или сюрикеном в руке точка и призрачная рамка из уголков размером с настоящий разброс следующего броска; пачка раскрывает её вокруг цели с бледными точками по числу кунаев; сведение стягивает в метку цели. Выключатель в настройках «Экран».
- Поток сюрикенов теряет точность: первый летит ровно, каждый следующий подряд шире; после паузы 0,6 с снова ровно.
- Снаряды сбивают друг друга в воздухе: кунаи и сюрикены против кунаев, сюрикенов, стрел, болтов и трезубцев. Оба разлетаются, падают, их можно подобрать, ранят после этого едва-едва. Заряженный кунай отбрасывает простой снаряд и летит дальше, чуть сбитый с курса и с меньшим зарядом; два заряженных падают оба. Свои и соклановцев не сталкиваются. Выключатель и дальность в конфиге сервера.
- Попадание сюрикена обрывает врагу складывание печатей: незаконченная цепочка рассыпается, чакра не тратится; готовая техника и заряженные точки целы. Не сквозь полный блок урона, не от своих и соклана; потом 1,5 с защиты (конфиг). Кунай печати не обрывает.
- Вид из-за плеча на своей клавише, по умолчанию F6 (в круге F5 его больше нет); ещё раз — прежний вид. Прицел там — метка в мире, куда правда смотрят глаза (блок, существо или даль), поэтому удар, постройка, броски, рывки и техники идут точно в неё; если её закрывает стена от камеры — приглушена. С кунаем рамка разброса стоит в той же точке. У тайдзюцу прицел прежний.
- Дальность камеры из-за плеча: ползунок в настройках «Экран», чтобы хвосты покрова не мешали.
- Из медитации выводят только клавиши движения (шаг, прыжок, присесть). Клики, колесо мыши, слоты, R, H, стрелки вида куная и схема тела больше не выводят; удар и толчок — по-прежнему.
- От аниматора: отскоки вперёд и вбок, сальто назад, рывок вниз: сразу уходит головой вниз и плавно переворачивается на ноги до касания земли.
- Сбивание у самого бросающего: кунай, брошенный навстречу, пока чужой ещё летит, теперь сбивает его, даже если встреча за шаг перед тобой (раньше чужой иногда успевал попасть первым). Сбитый тобой снаряд тебя уже не ранит, даже если упадёт на тебя.
- Приказы теневым клонам: держишь H (клавиша рассеивания клонов) — колесо приказов, короткое нажатие по-прежнему рассеивает. Колесо не останавливает ходьбу; мышь выбирает приказ, колесо мыши — кому (всем или одному — его силуэт в центре, а сам клон отмечен кольцом, видно только тебе), отпустил H — приказ, ПКМ — отмена. Теневых клонов нет — подсказка вместо колеса. В медитации H рассеивает, как раньше. Выключатель в настройках «Экран».
- Охрана: клоны стоят кольцом вокруг тебя со всех сторон, но прямо по взгляду никто не встаёт, чтобы прицел не упирался в своего клона; первые встают между тобой и тем, кто к тебе идёт, и перехватывают его; пока складываешь печати — кольцо теснее; далеко за врагом не уходят. Выключатель в конфиге сервера.
- Окружение: клоны встают ровно вокруг цели, на которую ты смотрел при приказе (или которую ударил последней), оставляя просвет с твоей стороны, чтобы не закрывать тебе цель, и бьют по очереди с разных сторон; выбыл клон — круг перестраивается; цель пропала или ушла далеко — снова охрана. Выключатель в конфиге сервера.

### Что проверить
- F6: вид из-за плеча и обратно; ползунок дальности камеры в «Экран»; метка прицела там, куда смотрят глаза.
- Прицел куная (уголки): размер по разбросу, пачка кунаев, сведение (Shift) только по тем, по кому прошёл прицел.
- Сюрикены потоком на ЛКМ; снаряды сбивают друг друга, сбитый тобой тебя не ранит.
- H: короткое нажатие рассеивает клонов, удержание открывает колесо; Охрана и Окружение.
- Гири: снять и выбросить из инвентаря.
- Медитация: выходит только от движения.
- Рывок вниз, отскоки, сальто, бег и перекаты.

### Известные мелочи
- На потолке в третьем лице камера заходит внутрь тела. Было ли так в 0.9.1.5, не проверено.
- Анимации глазами другого игрока по сети не проверены.
## 0.9.1.5-alpha — the hang on entering a world fixed; kunai looks Minato, Asuma's knife and senbon / Исправлено зависание при входе в мир; виды куная Минато, нож Асумы и сенбоны

_0.9.1.4 could hang on entering a world, please update. / 0.9.1.4 могла зависнуть при входе в мир, обновитесь._

### English
- 0.9.1.4 could hang on entering a world, please update. The hang was "Preparing spawn area: 0%" forever. Cause: converting old Kiriko kunai into the new look happened while the world was still loading, and opening an untouched loot chest (or waking comparators next to a container) at that moment waits for chunks that wait for it. Now nothing is converted while chunks load: it is queued and done a moment later in the server tick, a few at a time, and chests with unrolled loot are not touched at all (a Kiriko cannot be there; when you open one, it is converted as before). Your worlds lost nothing: 0.9.1.4 never got past loading, so they are as 0.9.1.3 left them.
- Three new kunai looks (approved pictures), next to Standard and Kiriko in the look choice in meditation, for the chakra steel and iron kunai:
  - Minato: one picture for the slot, hand and flight.
  - Asuma's knife: held in a reverse grip, blade down, by the rings.
  - Senbon: a bundle in the slot, one needle in the hand, on the ground, in a frame, in flight and stuck.
  - Only the look: damage and behaviour are a kunai's. These looks do not show the wrap dye, but the colour stays and comes back when you switch to Standard. The chakra glow follows each shape.
- Animations: a new fight stance with raised fists, punches and steps in a series, a guard, a strike taken; walking in a fight is a step and a held stance between steps. Hands folding seals are drawn from the model's own cubes (setting "Hands in seals": Silhouette by default, or Drawing); in first person they sit below the crosshair. A senbon held in the teeth is one thin needle from the right corner of the mouth, like a toothpick; the ordinary kunai in the teeth is unchanged.

### Русский
- 0.9.1.4 могла зависнуть при входе в мир, обновитесь. Висело на «Подготовка области спавна: 0%». Причина: перевод старых кунаев Кирико в новый вид шёл, пока мир ещё грузился, а заглянуть в нетронутый сундук с добычей (или разбудить компаратор рядом с контейнером) в этот момент — значит ждать куски мира, которые ждут нас. Теперь во время загрузки ничего не переделывается: всё встаёт в очередь и делается чуть позже, в тике сервера, по нескольку штук; сундуки с неразыгранной добычей не трогаются вовсе (Кирико там быть не может, а при открытии сундук переделается как раньше). Миры ничего не потеряли: 0.9.1.4 не прошла загрузку, они остались такими, как их оставила 0.9.1.3.
- Три новых вида куная (утверждённые картинки), рядом с обычным и Кирико в выборе вида в медитации, для куная из чакростали и железного:
  - Минато: одна картинка на слот, руку и полёт.
  - Нож Асумы: обратный хват, лезвие вниз, держат за кольца.
  - Сенбоны: пучок в слоте, одна игла в руке, на земле, в рамке, в полёте и воткнутая.
  - Только вид: урон и поведение как у куная. Краску обмотки эти виды не показывают, но цвет сохраняется и вернётся, если переключить на обычный. Свечение чакры идёт по форме каждого вида.

### Что проверить
- Вход в мир, где играли на 0.9.1.3 (и где были кунаи Кирико): загрузка не виснет, Кирико в сундуке, рамке, на земле и в инвентаре стали кунаем с видом Кирико.
- Новые земли: деревня, корабль, клад — сундуки при открытии с обычной добычей.
- Выбор вида в медитации: Минато, нож Асумы, сенбоны на кунае из чакростали и железном; в слоте, в руке от первого и третьего лица, бросок, воткнутый, в рамке; заряд — свечение по форме.
- Покрашенный кунай: в новых видах краски не видно, на обычном цвет вернулся.
- Не проверено в живой игре: вид у другого игрока по сети.
## 0.9.1.4-alpha — chakra steel, kunai looks, the Cross seal, single seals by LMB, charging one point, pixel hands, new katanas / Чакросталь, вид куная, печать Креста, одиночные печати по ЛКМ, заряд одной точки, пиксельные руки, новые катаны

_The fourth 0.9.1 build (everything gathered after 0.9.1.3). / Четвёртая сборка 0.9.1 (всё, что накоплено после 0.9.1.3)._

### English
- Chakra steel. Only the mod's chakra steel weapons take chakra and elements now: the kunai, shuriken (chakra steel) and the netherite katana (forged chakra steel). The list is the item tag chakrajutsu:chakra_weapons, so other mods' weapons can be added to it.
  - Chakra steel ingot: 1 netherite scrap + 8 iron ingots = 8 ingots. Kunai: an ingot over a stick (one per ingot: a kunai does not stack). Shuriken: one ingot = 8.
  - Forged chakra steel ingot: a netherite ingot + 4 chakra steel ingots. The netherite katana is now made from the iron katana with it at the smithing table (instead of a netherite ingot).
  - Iron kunai and iron shuriken: the old iron recipes. They do everything a kunai does (stance, throw, fan, volley, ricochet, parrying, dash to a stuck kunai at normal range, taijutsu, the course and walls) but take no chakra. The katana is now the iron katana and takes no chakra either.
  - Vanilla weapons no longer take chakra (owner's decision): swords, axes, mace, trident, bow, crossbow. Arrows and tridents no longer carry chakra or elements. RMB on Monkey with such a weapon shows a short hint "Iron does not hold chakra" / "This weapon does not hold chakra".
  - Old worlds: your kunai and shuriken became chakra steel and lose nothing. A charge left in an iron or vanilla weapon is simply gone, without errors.
  - The tooltip of every weapon of the mod says whether it takes chakra.
- Shadow clone: instead of the line with numbers, small silhouettes above the crosshair: one for each clone gathered, the next one fills while you infuse; the bigger the portion per clone, the taller they are.
- Meditation: the seal and point guide no longer opens by itself. LMB on the body scheme at the bottom of the screen opens and closes it; on hover the scheme is framed and a hint shows. The click does not hit, does not end the meditation and does not reach the world. The cursor is free in meditation while the guide setting is on; with it off the scheme is not clickable. With the HUD hidden there is no scheme to click.
- Katanas and scrolls: a 16×16 icon in the inventory, hotbar and HUD, the 32×32 picture in the hand, on the ground and in a frame (separate transforms), so the icons no longer ripple. The katana's curve is fixed in the drawing: the convex edge leads the strike. The chakra glow follows the blade with the new model.
- Pictures of the iron kunai, iron shuriken, both ingots, the scroll and both katanas (redrawn) are final.
- Kunai looks. The chakra steel kunai and the iron kunai have looks: standard and Kiriko. Pick it in meditation with the "‹ look ›" arrows above the body scheme. The wrap takes any dye, like leather armour (kunai + dye at the crafting table).
- Kiriko is now a look, not a separate item. The Kiriko recipe is gone; purple dye just dyes the wrap. Old Kiriko kunai from earlier versions turn into a chakra steel kunai with the Kiriko look wherever they are (inventory, ender chest, chests and other containers, shulker boxes in them, on the ground, in frames, stuck or flying), keeping name, enchantments and other properties.
- The Cross seal (shadow clone): RMB on the small ring inside the seal wheel. The hands fold the Cross and hold it until you infuse or cancel; you see it in first and third person, others see it too.
- Single seals by LMB: hold LMB on a seal in the wheel — the wheel closes and the hand holds that seal (you can run; holding costs nothing; others see it unless the seal is at God level). Release — the effect, then a cooldown. Not in taijutsu. Confrontation stays on LMB in the empty centre; LMB on the ring or the gap does nothing. Cost is fixed (felt by a novice, small for a master); effects do not grow with rank, only the cooldown gets shorter. All numbers are in the server config (soloSeals).
  - Tiger: a 6-block dash, no fall damage. Boar: a ram that hits and knocks back the first one ahead; if they hit a wall sideways in flight, they are stunned for 1 s, like after an uppercut (boarWallStun, boarWallSpeed; players and mobs, once per ram). Ox: petrify, takes one hit, any move ends it. Dog: a shield flash, pushes the near ones away, half damage while it lasts. Snake: one more dodge. Ram: gathers spirit fast while standing. Horse: the next run starts at full pace (not above the Tiger limit). Bird: a pulse — everyone alive within 24 blocks is outlined in chakra blue through walls. Hare: hear the steps of walkers far ahead. Rat: a few seconds without aura and steps, hidden from the Bird pulse, chakra sense and mobs; a hit or a technique ends it. Dragon: the next technique with perfect control (speed and multipliers only: it does not unlock techniques above your rank or raise the infusion limit). Monkey: nothing.
- RMB on a seal charges its point: while you hold RMB, chakra flows only into that point, if the seal is in your stance (otherwise a short hint). Works when the chain is empty or is exactly that one seal; with two or more seals RMB finishes the technique as before. A trial scheme: it can be switched off in the mod menu (Screen). Shunshin: when the Tiger is in your stance, a single folded Tiger + RMB charges its point, so shunshin is now done by releasing the wheel key.
- Seal pictures: a third style, pixel hands (48×48, coloured, approved). Mod menu → Screen → Seal pictures. The default and your choice are unchanged; the Cross is drawn with your own arms in every style.
- Animations: a new fight stance with raised fists, punches and steps in a series, a guard, a strike taken; walking in a fight is a step and a held stance between steps. Hands folding seals are drawn from the model's own cubes (setting "Hands in seals": Silhouette by default, or Drawing); in first person they sit below the crosshair. A senbon held in the teeth is one thin needle from the right corner of the mouth, like a toothpick; the ordinary kunai in the teeth is unchanged.

### Русский
- Чакросталь. Чакру и стихию теперь принимает только оружие мода из чакростали: кунай, сюрикен (чакросталь) и незеритовая катана (кованая чакросталь). Список — тег предметов chakrajutsu:chakra_weapons, в него можно добавить оружие других модов.
  - Слиток чакростали: 1 незеритовый лом + 8 железных слитков = 8 слитков. Кунай: слиток над палкой (один на слиток: кунаи не складываются в стопку). Сюрикен: из слитка 8 штук.
  - Слиток кованой чакростали: незеритовый слиток + 4 слитка чакростали. Незеритовая катана теперь делается из железной на столе кузнеца с ним (вместо незеритового слитка).
  - Железные кунай и сюрикен — по старым железным рецептам. Умеют всё, что кунай (стойка, бросок, веер, залп, рикошет, отбивание, рывок к воткнутому на обычную дальность, тайдзюцу, трасса и стены), но чакру не принимают. Катана теперь железная и чакру тоже не принимает.
  - Ванильное оружие больше не заряжается (решение автора): мечи, топоры, булава, трезубец, лук, арбалет. Стрелы и трезубец больше не несут чакру и стихию. ПКМ на Обезьяне с таким оружием — короткая подсказка «Железо не держит чакру» / «Это оружие не держит чакру».
  - Старые миры: твои кунаи и сюрикены стали чакростальными, ничего не теряют. Заряд, оставшийся в железном или ванильном оружии, просто пропадает, без ошибок.
  - В подсказке на каждом оружии мода написано, принимает ли оно чакру.
- Теневой клон: вместо строки с цифрами — маленькие силуэты над прицелом: по одному на каждого набранного клона, следующий наполняется по мере впуска; чем больше чакры на клона, тем они выше.
- Медитация: справка по печатям и точкам больше не открывается сама. Её открывает и закрывает ЛКМ по схеме тела внизу экрана; при наведении схема в рамке и рядом подсказка. Клик не бьёт, не прерывает медитацию и не доходит до мира. Курсор в медитации свободен, пока включена настройка справки; выключена — схема не нажимается. Со скрытым HUD схемы нет, нажимать нечего.
- Катаны и свитки: в инвентаре, хотбаре и на HUD своя картинка 16×16, в руке, на земле и в рамке — 32×32 (раздельные модели), значки больше не рябят. Изгиб катаны исправлен в рисунке: выпуклая режущая сторона идёт в удар первой. Покров чакры идёт по клинку и с новой моделью.
- Картинки железных куная и сюрикена, обоих слитков, свитка и обеих катан (перерисованы) окончательные.
- Вид куная. У куная из чакростали и железного есть вид: обычный и Кирико. Выбор — в медитации стрелками «‹ вид ›» над схемой тела. Обмотку красит любой краситель, как кожаную броню (кунай + краситель на верстаке).
- Кирико теперь вид, а не отдельный предмет. Рецепта Кирико больше нет, фиолетовый краситель просто красит обмотку. Старые кунаи Кирико из прошлых версий становятся кунаем из чакростали с видом Кирико, где бы ни лежали (инвентарь, эндер-сундук, сундуки и другие контейнеры, шалкеры в них, на земле, в рамках, воткнутые и в полёте), с именем, зачарованиями и прочими свойствами.
- Печать Креста (теневой клон): ПКМ по малому кольцу внутри колеса печатей. Руки складывают Крест и держат, пока не вольёшь чакру или не отменишь; видно от первого и третьего лица и другим.
- Одиночные печати по ЛКМ: зажми ЛКМ на печати в колесе — колесо закроется, рука держит эту печать (можно бежать, удержание чакру не тратит, другие видят печать, если она не на уровне Бога шиноби). Отпустил — эффект, потом откат. В тайдзюцу не работает. Конфронтация осталась на ЛКМ в пустом центре; на кольце и в зазоре ЛКМ ничего не делает. Цена фиксированная (заметна новичку, мала мастеру); эффект с рангом не растёт, короче становится только откат. Все числа — в серверном конфиге (soloSeals).
  - Тигр: рывок на 6 блоков без урона от падения. Кабан: таран, бьёт и отбрасывает первого впереди; врезался в полёте боком в стену — оглушён на 1 с, как от апперкота (boarWallStun, boarWallSpeed; игроки и мобы, раз за таран). Бык: окаменение, держит один удар, любое движение снимает. Собака: вспышка щита, отталкивает ближних, пока держится — урон вдвое меньше. Змея: ещё одно уклонение. Баран: быстрый набор чакры духа стоя. Лошадь: следующий разгон сразу с полного темпа (не выше предела Тигра). Птица: импульс — всё живое в 24 блоках обведено синим силуэтом сквозь стены. Заяц: слышны шаги идущих далеко впереди. Крыса: несколько секунд без ауры и шагов, не видно импульсу Птицы, чутью и мобам; удар или техника снимают. Дракон: следующая техника с идеальным контролем (только скорость и множители: техники выше ранга не открывает и предел вливания не поднимает). Обезьяна: ничего.
- ПКМ по печати заряжает её точку: пока держишь ПКМ, чакра идёт только в эту точку, если печать в стойке (иначе короткая подсказка). Работает при пустой цепочке или если в ней ровно эта печать; при двух и больше печатях ПКМ, как раньше, завершает технику. Пробная схема: выключается в меню мода («Экран»). Шуншин: когда Тигр в стойке, один сложенный Тигр + ПКМ заряжает его точку, поэтому шуншин теперь — отпусканием клавиши колеса.
- Вид печатей: третий вариант — пиксельные руки (48×48, цветные, утверждены). Меню мода → «Экран» → «Вид печатей». Вид по умолчанию и твой выбор не меняются; Крест во всех вариантах рисуется твоими руками.

### Что проверить
- Крафт: слиток чакростали, кунай и сюрикен из него, кованая чакросталь, незеритовая катана на столе кузнеца; железные кунай и сюрикен.
- ПКМ на Обезьяне с железным кунаем, железной катаной, ванильным мечом и луком — подсказка, заряда нет; с кунаем из чакростали — как раньше.
- Старый мир: кунаи и сюрикены на месте и заряжаются.
- Впуск теневого клона: силуэты над прицелом.
- Медитация: ЛКМ по схеме тела — справка открывается и закрывается, медитация не прерывается.
- Катаны и свитки в инвентаре и в руке.
- Вид куная: стрелки «‹ вид ›» над схемой тела в медитации, Кирико на обычном и железном кунае; краситель на обмотку.
- Старый мир с кунаем Кирико: он стал кунаем из чакростали с видом Кирико, имя и зачарования на месте (в сундуке, рамке, воткнутый).
- Крест: ПКМ по кольцу — руки держат печать до впуска; со стороны видно.
- Одиночные печати: зажать ЛКМ на печати и отпустить — каждый навык; ЛКМ на кольце ничего, в центре — стойка; в тайдзюцу не работает.
- Кабан: таран в стену — цель оглушена; на открытом месте — нет.
- Птица: силуэты за стеной; Крыса прячет от импульса.
- ПКМ по печати в стойке — заряд только её точки; цепочка из двух и больше печатей + ПКМ — техника, как раньше; шуншин — отпусканием клавиши колеса.
- Пиксельные руки в колесе, стойке и медитации при GUI 2, 3, 4.
- Новые катаны в руке, сбоку и в слоте, покров по клинку.
- Не проверено в живой игре: вис с катаной, рывок и вис в покрове Курамы, Лошадь и Заяц на настоящем бегу (проверены автотестом и по журналу), показ одиночной печати другому игроку по сети.
## 0.9.1.3-alpha — leg weights drop, kunai fan, the Cross seal and the new shadow clone, katanas / Сброс гирь, веер кунаев, печать Креста и новый теневой клон, катаны

_The third 0.9.1 build. / Третья сборка 0.9.1._

### English
- Dropping the leg weights: a key of its own, B by default ("Drop leg weights"). The character bends down, unstraps them, holds them out for a moment and lets go. They hit the ground with a dull thud, a dust column and crack marks on the blocks around (the blocks stay whole). Everyone near feels the ground shake, stronger the closer they are; no damage, no knockback; it obeys the same setting as the landing shake. Dropped from higher up, the hit is stronger. The weights stay on the ground as an item. If they were worn 5 minutes in a row, the legs feel light: +30% speed for 10 seconds. Taking them off and on quickly does not stack it. The ground shakes at most once per 10 seconds per player. All numbers are in the server config (weightsBoost, weightsBoostSeconds, weightsWornMinutes, weightsShakeCooldown).
- Kunai fan by Shift: Shift pressed just now and a throw = a fan, even when you look at an enemy. Shift held longer than 0.4 s (kunaiFanTicks = 8 in the server config) = aiming at targets, no fan, as before. Fan size comes from shurikenjutsu (1 at Academy rank, then one per rank, up to 5), never more kunai than you have; one kunai is a normal throw. A throw without Shift is unchanged, and so are the Sannin's fan in a jump, ricochets and parrying.
- The Cross seal: Shadow Clone is now one seal of its own, as in the original. Inside the seal wheel there is a thin quiet ring between the empty centre and the 12 seals. Only RMB on the ring makes the Cross; moving the cursor across it does nothing, with no highlight or sound. RMB in the centre is still the concentration seal, LMB is Confrontation; small gaps on both sides of the ring do nothing, so a near miss changes nothing. The Cross needs both hands (not while hanging). If you don't know the technique, RMB on the ring shows a short hint. Ram → Snake → Tiger is now only the ordinary clone.
- Shadow clone, new model: the chakra slider sets how much chakra each clone gets (fixed at the start of the infusion, so all are alike), and how long you infuse sets how many: every full portion adds one more clone, with a short sound and a line above the hotbar, up to a limit by skill (2 for a beginner, 8 for a master). You pay yin; half of it becomes the clone's yang (its health: hits take it, empty = it vanishes), half its yin (techniques and chakra movement later; empty = it lives on without chakra). This chakra is taken from you while the clone lives; when you dispel it (H, G, time) the rest comes back; a clone broken by hits returns only its yin. Each clone has its own order, techniques flag and stance field (the clone window is coming later). Its brain is separate from the body, so NPCs can use it later; for now it keeps near you, hits whoever hits you or whom you hit, and on Guard helps with Rasengan.
- The chakra slider now also paces infusion into any technique, with the same multiplier as filling the points: bigger portion = fills faster, smaller = finer. The limit, overfill and damage from the infused amount are unchanged; the normal portion is as before.
- Katanas: the approved textures and models. The first-person view was tuned (only translation and scale changed: translation [1.13, 8.2, 2.94] → [1.13, 4.6, 1.13], scale [1.36, 1.36, 0.68] → [0.95, 0.95, 0.68], both hands, both katanas), so the long blade no longer covers the screen. A charged katana now carries the chakra shroud along its own blade, like a kunai (the kiriko kunai too).
- New icon for the training dummy (its look in the world is unchanged). The shuriken look is final. One scroll picture for all techniques, Rasengan and Chidori too; the name tells which technique it is.
- Animations: a new fight stance with raised fists, punches and steps in a series, a guard, a strike taken; walking in a fight is a step and a held stance between steps. Hands folding seals are drawn from the model's own cubes (setting "Hands in seals": Silhouette by default, or Drawing); in first person they sit below the crosshair. A senbon held in the teeth is one thin needle from the right corner of the mouth, like a toothpick; the ordinary kunai in the teeth is unchanged.

### Русский
- Сброс гирь: отдельная клавиша, по умолчанию B («Сбросить гири»). Персонаж наклоняется, отстёгивает их, на миг держит перед собой и роняет. Глухой удар, столб пыли и трещины на блоках вокруг (блоки целы). Все рядом чувствуют дрожь, вблизи сильнее; без урона и отброса, по той же настройке, что тряска при приземлении. С высоты удар сильнее. Гири остаются лежать предметом. Если их носили 5 минут подряд, ноги становятся лёгкими: +30% скорости на 10 секунд. Быстро снять-надеть — не копится. Земля дрожит не чаще раза в 10 секунд на игрока. Все числа в серверном конфиге (weightsBoost, weightsBoostSeconds, weightsWornMinutes, weightsShakeCooldown).
- Веер кунаев по Shift: Shift только что нажат и бросок — веер, даже если смотришь на врага. Держишь Shift дольше 0,4 с (kunaiFanTicks = 8 в серверном конфиге) — сведение на цели, веера нет, как раньше. Число кунаев в веере — от сюрикендзюцу (1 у академии и по одному за ранг, до 5), не больше, чем есть; один кунай — обычный бросок. Бросок без Shift, веер Санина в прыжке, рикошет и отбивание не изменились.
- Печать Креста: теневое клонирование теперь — одна своя печать, как в оригинале. Внутри колеса печатей, между пустым центром и 12 печатями, тонкое тихое кольцо. Крест складывается только по ПКМ на кольце; провести курсор через него — ничего, ни подсветки, ни звука. ПКМ в центре — по-прежнему концентрация, ЛКМ — Конфронтация; по обе стороны кольца небольшой зазор, промах ничего не меняет. Крест складывают обе руки (в висе нельзя). Техника неизвестна — по ПКМ на кольце короткая подсказка. Баран → Змея → Тигр теперь только обычный клон.
- Теневой клон, новая модель: ползунок порции — сколько чакры получит каждый клон (фиксируется в начале впуска, все одинаковые), время впуска — сколько их: каждая полная порция — ещё клон, с коротким звуком и строкой над хотбаром, до предела по умению (2 у новичка, 8 у мастера). Платишь инь; половина становится ян клона (здоровье: удары списывают её, кончилась — рассеялся), половина — его инь (техники и движение на чакре — позже; кончилась — жив, но без чакры). Эта чакра снята с тебя, пока клон жив; рассеял сам (H, G, время) — остаток возвращается; разбитый ударами возвращает только инь. У каждого клона свой приказ, флаг техник и поле под стойку (окно клонов — позже). Мозг отделён от тела, потом им смогут пользоваться NPC; пока клон держится рядом, бьёт тех, кто бьёт тебя или кого бьёшь ты, а на «Охране» помогает с Расенганом.
- Ползунок порции теперь задаёт и скорость впуска в любую технику, тем же множителем, что вливание в точки: больше порция — быстрее, меньше — точнее. Предел, перелив и урон от влитого не меняются; обычная порция — как раньше.
- Катаны: утверждённые текстуры и модели. Вид от первого лица подогнан (правились только translation и scale: translation [1.13, 8.2, 2.94] → [1.13, 4.6, 1.13], scale [1.36, 1.36, 0.68] → [0.95, 0.95, 0.68], обе руки, обе катаны), длинный клинок больше не закрывает экран. Заряженная катана теперь несёт покров чакры по своему клинку, как кунай (и кирико-кунай тоже).
- Новая иконка манекена (вид в мире прежний). Вид сюрикена окончательный. Одна картинка свитка на все техники, и на Расенган с Чидори; какая техника — видно по названию.

### Что проверить
- B с гирями: поза, удар, пыль, трещины, дрожь у второго игрока рядом; с высоты; ускорение только после 5 минут в гирях.
- Кунай в стойке: нажать Shift и сразу бросить — веер, смотря на врага; держать Shift — сведение.
- Колесо печатей: провести курсор через малое кольцо — ничего; ПКМ по нему — теневой клон; ПКМ в центре — концентрация; ПКМ на Обезьяне — как раньше.
- Теневой клон: порция ползунком меньше/больше — клоны слабее/крепче; дольше держать впуск — больше клонов; рассеять H — чакра вернулась.
- Катаны от первого и третьего лица, в левой руке, в рамке; заряд чакрой и ветром по клинку.
- Не проверено в живой игре: вид катаны от третьего лица в бою и в висе, дрожь у второго живого игрока, вис с Крестом. Покров Курамы после перезахода в мир снимается (так устроено: состояние не сохраняется).
## 0.9.1.2-alpha — Kurama's cloak, shadow clone, Rasengan and Chidori / Покров Курамы, теневой клон, Расенган и Чидори

_The second 0.9.1 build: Kurama's cloak to try on, the shadow clone, Rasengan and Chidori with their look in the hand, approved item textures. / Вторая сборка 0.9.1: покров Курамы на пробу, теневой клон, Расенган и Чидори с видом в руке, утверждённые текстуры предметов._

**EN**
- Kurama's cloak, look only (the artist): /chakrajutsu cloak kurama <1|2|3|4|6|9> on, /chakrajutsu cloak off (operator). Every stage that is drawn: 1–3 tails, the second stage, the skeleton at 6, the golden union at 9; on all fours when running. Seen by everyone nearby, lasts until death, logout or off. No power and no extra chakra yet. Checked in a hidden client on every stage: standing, walking, running, jump, seals, water, wall, ceiling, armour with a kunai, all three cameras. FPS 116–118 with and without the cloak. Not checked yet: dash, hang, a second player's view, relog.
- /dev jutsu rasengan | chidori | off: only shows the technique in the hand, no damage, no scroll needed (the artist).
- Shadow Clone Jutsu (scroll, Genin control, 60–150 chakra). The Clone seals Ram → Snake → Tiger, then LMB in the wheel: that is the cross, and it makes shadow clones instead of plain ones. Without the cross you get the usual clone. LMB in the wheel with no seals is still Confrontation (the stance).
- Shadow clones are solid and fight for real: they attack whoever hit you or whoever you hit, at 60% of your punch. Any hit dispels one; a fall does not.
- The body chakra is split evenly between you and the clones. When a clone dispels (a hit, H or G, or its time runs out), its share comes back to you.
- How many: 1 at the threshold, up to 3 at full chakra, up to 8 once the technique is mastered. 8 is the cap for FPS. They live 30–90 seconds.
- Rasengan and Chidori, with no seals: open the wheel, hover over the Monkey with an empty hand and hold RMB.
  - With no element you get the Rasengan. It needs Sannin control; from Jonin up you can make it alone, but it can slip. Below Jonin you can only make it with your own shadow clone within 4 blocks.
  - With Lightning you get the Chidori. It needs Jonin control.
  - Any other element, a technique you have not learned, or no clone nearby gives a plain palm charge, with a short hint.
- How the ball works:
  - It grows while you hold RMB. Past the normal limit it overpours, like other techniques.
  - Let go before the threshold and it scatters. After the threshold it stays in the hand for a while (Rasengan 12 s, Chidori 6 s) and slowly melts.
  - LMB on an enemy strikes. G (dispel) cancels it.
  - The dash strike (LMB on a highlighted enemy) carries the ball too, so a fight can open with a dash.
  - The strike is technique damage, not a taijutsu hit: it cannot be parried in a duel, but a ready Snake dodges it. Rasengan 14–32 with a strong knockback; Chidori 16–36, pierces lightning defence.
- Scrolls of Rasengan and Chidori, blue and pale violet. They are learned like any scroll: keep it open in the hotbar and land the strikes. While the scroll is open, early slips and early releases also count as practice, up to half of the required repetitions. /chakrajutsu level … god and the commands that grant techniques include both.
- The ball in the hand is the artist's look (HandJutsu): it grows from the threshold to the normal limit, overpour does not inflate it further.
- Approved textures (texture artist): Kiriko kunai, leg weights, course key, shinobi journal; course start, checkpoint and finish blocks (top and sides). Shuriken, both katanas, the dummy and the scroll keep their old look for now.
- Fixed: after dying on a wall or ceiling the view stayed upside down after respawn.

**RU**
- Покров Курамы, только вид (художник): /chakrajutsu cloak kurama <1|2|3|4|6|9> on, /chakrajutsu cloak off (оператор). Все нарисованные стадии: 1–3 хвоста, вторая стадия, скелет на 6, золотой союз на 9; на бегу на четвереньках. Виден всем рядом, держится до смерти, выхода или off. Силы и запаса чакры пока не даёт. Проверил в скрытом клиенте на каждой стадии: стоит, идёт, бежит, прыжок, печати, вода, стена, потолок, броня с кунаем, все три камеры. FPS 116–118 и с покровом, и без. Пока не проверены: рывок, вис, вид для второго игрока, перезаход.
- /dev jutsu rasengan | chidori | off: только показ техники в руке, без урона и без свитка (художник).
- Теневое клонирование (свиток, контроль Генина, 60–150 чакры). Печати клонирования Баран → Змея → Тигр, затем ЛКМ в колесе: это крест, и выходят теневые клоны. Без креста — обычный клон. ЛКМ в колесе без печатей, как и раньше, — Конфронтация (стойка).
- Теневые клоны плотные и дерутся по-настоящему: бьют того, кто бил тебя, или кого бил ты, на 60% твоего удара. Любой удар рассеивает клона, падение — нет.
- Чакра тела делится поровну между тобой и клонами. Рассеялся клон (удар, H или G, кончилось время) — его доля возвращается к тебе.
- Сколько: 1 у порога, до 3 при полной чакре, до 8, когда техника освоена. 8 — предел ради FPS. Живут 30–90 секунд.
- Расенган и Чидори, без печатей: открой колесо, наведи на Обезьяну с пустой рукой и держи ПКМ.
  - Без стихии получается Расенган. Нужен контроль Саннина; от Джонина можно и одному, но может сорваться. Ниже Джонина — только с твоим теневым клоном не дальше 4 блоков.
  - С Молнией получается Чидори. Нужен контроль Джонина.
  - Другая стихия, невыученная техника или нет клона рядом — просто заряд ладони и короткая подсказка.
- Как ведёт себя шар:
  - Растёт, пока держишь ПКМ. Сверх обычного предела — перелив, как у других техник.
  - Отпустил до порога — рассеялся. После порога шар держится в руке (Расенган 12 с, Чидори 6 с) и понемногу тает.
  - ЛКМ по врагу — удар. G (рассеивание) — отмена.
  - Рывок с ударом (ЛКМ по подсвеченному врагу) тоже несёт шар: бой можно начать рывком.
  - Удар — урон техники, а не тайдзюцу: в поединке не отбивается, но готовая Змея уклоняется. Расенган 14–32 и сильный отброс; Чидори 16–36, пробивает защиту от молнии.
- Свитки Расенгана и Чидори, синий и бледно-фиолетовый. Учатся как любой свиток: держи развёрнутым в хотбаре и попадай. Пока свиток развёрнут, ранние срывы и отпускания до порога тоже засчитываются в учёбу, до половины нужных повторений. /chakrajutsu level … god и команды выдачи техник дают обе.
- Шар в руке — вид художника (HandJutsu): растёт от порога до обычного предела, перелив сверх него его больше не раздувает.
- Утверждённые текстуры (братик по текстурам): кунай Кирико, гири, ключ трассы, дневник шиноби; блоки старта, отметки и финиша трассы (верх и бока). Сюрикен, обе катаны, манекен и свиток пока прежние.
- Исправлено: если умер на стене или потолке, после возрождения вид оставался перевёрнутым.

**Что проверить**
- /chakrajutsu cloak kurama 1, 2, 3, 4, 6, 9 on: бегай, прыгай, по стене, по воде, рывок, вис; посмотри с другого игрока, перезайди; /chakrajutsu cloak off.
- /dev jutsu rasengan и chidori — только вид.
- Новые текстуры: иконки, в руке, на земле, блоки трассы.
- Баран → Змея → Тигр и ЛКМ: появились теневые клоны. Без ЛКМ — обычный клон. ЛКМ без печатей — стойка, как раньше.
- Ударь моба при клонах: клоны бросаются на него и наносят урон. Ударь клона — он исчезает, чакра в теле прибавилась. H убирает всех, чакра возвращается.
- С полной чакрой и освоенной техникой клонов больше. Посмотри FPS при 8.
- Без стихии ПКМ на Обезьяне с пустой рукой: шар растёт, отпустил — держится, ЛКМ по мобу — сильный удар с отбросом.
- С Молнией то же самое даёт Чидори. С Огнём — просто светится ладонь.
- Проверь подсказки: без свитка — «не знаешь такой техники»; с низким контролем и без клона — «нужен теневой клон рядом».
- Рывок с ударом при готовом шаре. Удар в поединке: отбить нельзя, Змея уклоняется.

## 0.9.1.1-alpha — Weapons and higher-rank techniques / Оружие и техники рангом выше

_0.9.1: techniques, tailed-beast cloaks and weapons. The first build: shuriken, katana and two stronger techniques. / 0.9.1: техники, покровы хвостатых и оружие. Первая сборка: сюрикен, катана и две техники посильнее._

**EN**
- Shuriken: crafted from 4 iron ingots in a diamond, 8 at a time, stacks to 16. It does what the kunai does: the stance, parrying, chakra and element charge, lock-on volleys and ricochets. It is lighter: a shorter wind-up, flies 30% faster and barely drops, but hits for 3.5 instead of 6. A normal throw is a fan from the fingers: 1 shuriken at Academy rank, then one more per rank of shurikenjutsu, up to 5 for a Sannin. The fan only takes shuriken; kunai fly with kunai. In flight it spins flat. The katana look is still a placeholder: katana.png and netherite_katana.png get replaced by the artist without code changes; the shuriken look is final.
- The fan is a shared mechanism for any thrown weapon. For the kunai it waits for a decision on how to switch it on (the "shotgun" idea).
- Katana: crafted like a sword with an iron blade on a stick (diagonal); netherite katana on the smithing table from the iron one. Damage and speed are between a sword and an axe: iron 7 at 1.3 hits a second (sword 6 at 1.6, axe 9 at 0.9), netherite 9. Kenjutsu makes it stronger, up to +30% for a God of Shinobi, and every hit trains kenjutsu. It is charged with chakra and an element like any sword (Monkey, RMB). In taijutsu it is a blade: a line attack is a slash, and you can parry slashes with it like with a kunai. No new keys.
- Great Fire Annihilation (Fire, Jonin control, 75–400 chakra). Seals: Tiger → Ram → Monkey → Boar → Horse → Horse (in canon it is a single Horse). A wall of fire 9–15 blocks wide and 3–4 high rolls 14–22 blocks forward and burns everyone it covers for 30–90 in total, setting grass and wood alight.
- Water Dragon (Water, Chunin control, 70–250 chakra). Seals: Ox → Monkey → Hare → Rat → Boar → Bird → Dragon (the first six of the canon 44, plus the Dragon). A snake of water flies along your view and turns to the enemy under your crosshair: 20–45 damage, a strong knockback, puts out fire on its way.
- Both can be overpoured like the others, but they beat an overpoured lower technique on the same chakra: the Annihilation deals 0.225 damage per chakra to each target, a Fireball poured to 400 only 0.09; the Dragon 0.18 against 0.11. Their look is temporary (particles); the artist will draw them.
- Help for the Boar fixed: it is the piercing strike (Tiger + Boar, LMB during a dash at an enemy): +30% damage, up to +50% on the run, knocks back. Ordinary hits get nothing from the Boar since 0.9.0.8. The Bird's line mentions the dash cost and the eyes. In the 2x2 and Ancord translations the Horse and Tiger lines matched the main Russian ones.

**RU**
- Сюрикен: крафт из 4 железных слитков ромбом, 8 штук, стопка 16. Умеет всё, что кунай: стойка, отбивание, заряд чакрой и стихией, залп по целям, рикошет. Легче: замах короче, летит на 30% быстрее и почти не падает, бьёт на 3,5 вместо 6. Обычный бросок — веер из пальцев: 1 у академии и ещё по одному за ранг сюрикендзюцу, до 5 у Санина. Веер берёт только сюрикены, кунаи летят с кунаями. В полёте крутится плашмя. Вид катан пока временный: katana.png и netherite_katana.png художник заменит без правки кода; вид сюрикена окончательный.
- Веер — общий механизм для любого метательного. Для куная ждёт решения, как его включать (идея «дробовик»).
- Катана: крафт как меч, железное лезвие на палке по диагонали; незеритовая — на столе кузнеца из железной. Урон и скорость между мечом и топором: железная 7 и 1,3 удара в секунду (меч 6 и 1,6, топор 9 и 0,9), незеритовая 9. Кендзюцу усиливает её до +30% у Бога шиноби, каждое попадание его растит. Заряжается чакрой и стихией, как любой меч (Обезьяна, ПКМ). В тайдзюцу это клинок: удар линией — разрез, и разрезы ею можно отбивать, как кунаем. Новых клавиш нет.
- Великое огненное уничтожение (огонь, контроль Джонина, 75–400 чакры). Печати: Тигр → Баран → Обезьяна → Кабан → Лошадь → Лошадь (в каноне — одна Лошадь). Стена огня шириной 9–15 и высотой 3–4 катится вперёд на 14–22 блока и жжёт каждого, кого накрыла, всего на 30–90, поджигает траву и дерево.
- Водяной дракон (вода, контроль Чунина, 70–250 чакры). Печати: Бык → Обезьяна → Заяц → Крыса → Кабан → Птица → Дракон (первые шесть из 44 канонических и Дракон). Поток воды змеёй летит по взгляду и доворачивает к врагу под прицелом: 20–45 урона, сильный отброс, по пути тушит огонь.
- Обе переливаются, как остальные, но на ту же чакру выгоднее перелитой техники ниже: Уничтожение — 0,225 урона за единицу чакры каждому, огненный шар, перелитый до 400, — 0,09; Дракон — 0,18 против 0,11. Вид временный (частицы), нарисует художник.
- Справка Кабана исправлена: это удар насквозь (Тигр + Кабан, ЛКМ во время рывка к врагу): урон +30%, на бегу до +50%, отбрасывает. Обычным ударам Кабан с 0.9.0.8 ничего не даёт. У Птицы добавлены цена рывка и глаза. В переводах 2x2 и Анкорд строки Лошади и Тигра теперь как в основном русском.

**Что проверить / What to check**
- Сюрикены в руке, ПКМ-бросок: веер растёт с /level shuriken; кунай в руке сюрикены из хотбара не берёт.
- Катана: удар медленнее меча, сильнее; заряд Обезьяной; в тайдзюцу разрез и отбивание.
- Свитки двух новых техник из творческой вкладки; Уничтожение по толпе мобов, Дракон в моба за огнём.
- FPS при Уничтожении, перелитом до предела.
## 0.9.0.18-alpha — Twelve Points / Двенадцать точек

**EN**
- Byakugan: the world stays black and white, but chakra and techniques keep their colour: fire, lightning, wind, mist and technique particles, chakra scraps and points, the shroud, the glove, a charged kunai, the Snake's water. Another body is dark with coloured channels and points. Behind a wall only what is visible anyway is coloured. The filter costs about 0.1 ms a frame.
- The /dev sense label about yourself now hangs in the world above your head: in first person you see it only by looking up; on walls and ceilings it follows the body's "up"; from behind it is above the head. Two lines: "I see chakra: N bl., through walls: …" and "seen from: N bl." (for an observer with the Bird and the same sense; with empty points it says so and gives the calm-body range). The lines no longer overlap.
- Vignettes (fast run, tension, infuse, rhythm) no longer darken text: /dev sense labels, player names, /dev chakra and HUD text draw on top.
- The wall grab Shift + RMB never worked in 0.9.0.17 (the "already holding" check was true on any wall). Fixed and checked in a real client: empty hand, kunai, a block in hand, with and without the Monkey, side and front walls, middle and edge. No block is placed and no kunai thrown.
- Shift + RMB on a ceiling hangs you under it like an ordinary grab; without the Monkey you slide off.
- Walking on walls and ceilings: Shift smoothly lowers the camera towards the surface like a crouch, and the body crouches.
- On walls and ceilings the body now has running arms (the run pose was never applied there).
- Seals while walking on walls and ceilings use two hands at normal speed. One hand and half speed only while hanging.

**RU**
- Бьякуган: мир чёрно-белый, но чакра и техники остаются цветными (огонь, молния, ветер, туман, частицы техник, клочья и точки, покров, перчатка, заряженный кунай, вода Змеи). Чужое тело тёмное, каналы и точки цветные.
- Надпись /dev sense о себе висит над головой в мире, двумя строками: как далеко я вижу чакру и с какого расстояния видно меня.
- Виньетки больше не затемняют надписи, ники и текст HUD.
- Зацеп со стены Shift + ПКМ починен (в 0.9.0.17 не работал никогда), проверен в настоящем клиенте; на потолке Shift + ПКМ даёт вис.
- На стене и потолке: Shift опускает камеру, у тела есть руки бега, печати двумя руками с обычной скоростью (одной рукой — только в висе).

**Что проверить / What to check**
- Бьякуган у огня и игрока с покровом: мир серый, чакра и огонь цветные.
- /dev sense: надпись над головой, видна при взгляде вверх; быстрый бег не темнит надписи.
- Стена: Shift — камера ниже; Shift + ПКМ по блоку под ногами — зацеп; потолок — вис.
- Бег по стене, вид сзади: руки бегут. Печати на стене — двумя руками.
## 0.9.0.17-alpha — Twelve Points / Двенадцать точек

_0.9.0 «Twelve Points»: the stance of 12 seals charges 12 points of the body, and running, the shield, the eyes and strikes all hang on them. / 0.9.0 «Двенадцать точек»: стойка из 12 печатей заряжает 12 точек тела, а от них зависят бег, щит, глаза и удары._

**EN**
- Chakra sense reaches further with skill in sensing, without the Hare too: 16 blocks for a beginner (as before), then 18 for Genin, 21 Chunin, 24 Jonin, 28 Sannin and 32 for a God of Shinobi, growing smoothly between ranks. The Hare still widens it up to 64. With the Bird, a God sees chakra twice as far, and mobs behind walls up to 16 blocks instead of 8. Server config: senseBaseLeast, senseBaseMost.
- The Sharingan and the Byakugan light up by themselves while the Bird point holds chakra, and fade out smoothly when it runs dry. The outside look fades with them.
- Byakugan in first person: the world turns black and white in a circle spreading from the centre over a third of a second. Other bodies are dark, with the channels and every point inside, empty ones too. From afar only the channels and the glow of full points show. Client config: dojutsuView, dojutsuViewStrength.
- Sharingan: the world stays unfiltered; another body shows its outline and its seal points in their element's colour. Empty points and channels are not shown.
- Eyes enlarge the Bird point: Sharingan with 1, 2 and 3 tomoe ×1.2, ×1.35 and ×1.5, Byakugan ×2. Server config.
- Elements: an attack with the element that beats the defence's element goes past 30% of that defence (fire > wind > lightning > earth > water > fire). For example a water kunai against a fire Dog shield, or lightning against an earth Ox shroud. Works for charged weapons, the hand and techniques. The reverse, the same element and plain chakra are unchanged. Server config elementPierce.
- Techniques cost ×1.3 chakra, shrouds (Ox, hand) and weapon charging ×1.5. A beginner can still cast every technique. Server config: jutsuCostMult, shroudCostMult, weaponCostMult.
- For development: /dev sense (on/off) draws thin spheres for your sense range and the through-walls boundary, and above players and mobs how far their chakra is seen by you in view and through walls, how far they are and whether you see it now.
- A technique can be poured past its normal maximum, as far as your skill allows: the limit is the usual one times the control growth (×1 for a beginner, ×2 for a Sannin, ×10 for a God of Shinobi, smoothly in between). Past the maximum each drop gives less: damage grows as the square root of the overpour, size as its power 0.3 (×10 chakra ≈ ×3.2 damage and ×2 size), never past ×2.5 size. A higher-rank technique is still the better use of the same chakra. Fireball, Great Breakthrough, Earth Wall, Lightning Strike and Hiding Mist; Body Flicker, Substitution and clones do not grow. A low sound marks the moment the pour goes past the usual maximum. Server config: overfillDamageExp, overfillSizeExp.
- Lit Sharingan and Byakugan burn the Bird point: a full point lasts 3 minutes for a beginner, 5 Genin, 8 Chunin, 12 Jonin, 18 Sannin, 30 for a God, whatever the number of seals. Server config: eyesMinutesLeast, eyesMinutesMost.
- A dash to a highlighted enemy, in front of it or behind its back, needs chakra in the Bird (6) and spends it. Without it there is no dash: the Bird icon on the body map blinks red, and Ctrl + jump no longer flies straight into the enemy instead. The Boar's piercing strike still does not need the Bird. Exception as before: the enemy you just threw with a grab.
- A strong air dash (R) with an empty Tiger no longer happens. Any new value of the legs from the server used to forget the chakra just spent, so an empty Tiger looked full again on your side; and a lone Tiger costs ×1.3, which the client did not count. Now the client waits for the server to confirm the spending. A little chakra gives a weak dash, none gives none.
- Standing on a wall: Shift + RMB on the block you stand on (or the next one in the same wall within reach) grabs it, like the usual Shift grab: without the Monkey you slide off after half a second, with it you hang. RMB then places nothing, eats nothing, throws no kunai. Shift on a wall still keeps you from stepping onto another plane. The Shift hint by the crosshair shows it.
- The chakra slider no longer turns slower when you spin the wheel fast: it used to swallow every step in the same direction within 60 ms. Now only the duplicate of a single click is dropped; one slow click is still exactly one step.
- For development: /dev chakra (on/off) shows live yin and yang with limits, every stance point (charge / capacity / %), palm and weapon, what is poured into the technique (poured / normal max / current limit / damage and size multipliers) and spending per second. Works together with /dev sense.

**RU**
- Чутьё чакры растёт с искусством сенсорики и без Зайца: у новичка 16 блоков (как было), у Генина 18, Чунина 21, Джонина 24, Санина 28, у Бога шиноби 32, между рангами плавно. Заяц по-прежнему раздвигает его до 64. С Птицей Бог видит чакру вдвое дальше, а мобов за стенами — до 16 блоков вместо 8. Серверный конфиг: senseBaseLeast, senseBaseMost.
- Шаринган и Бьякуган загораются сами, когда в точке Птицы есть чакра, и плавно гаснут, когда она кончилась. Вид снаружи гаснет вместе с ними.
- Бьякуган от первого лица: мир становится чёрно-белым, круг расходится от центра за треть секунды. Чужие тела тёмные, внутри видны каналы и все точки, даже пустые. Вдали видны только каналы и свечение полных точек. Настройки клиента: dojutsuView, dojutsuViewStrength.
- Шаринган: мир без фильтра, у чужого тела контур и точки печатей цвета их стихии. Пустые точки и каналы не видны.
- Глаза увеличивают точку Птицы: Шаринган с 1, 2 и 3 томоэ — ×1,2, ×1,35 и ×1,5, Бьякуган — ×2. Серверный конфиг.
- Стихии: атака стихией, которая сильнее стихии защиты, проходит мимо 30% этой защиты (огонь > ветер > молния > земля > вода > огонь). Например, водный кунай против огненного щита Собаки или молния против земляного покрова Быка. Работает для заряженного оружия, руки и техник. Обратный случай, одинаковые стихии и обычная чакра — как раньше. Серверный конфиг elementPierce.
- Техники стоят ×1,3 чакры, покровы (Бык, рука) и зарядка оружия ×1,5. Каждую технику новичок по-прежнему может выпустить. Серверный конфиг: jutsuCostMult, shroudCostMult, weaponCostMult.
- Для разработки: /dev sense (вкл/выкл) показывает тонкими сферами твоё чутьё и границу «сквозь стены», а над игроками и мобами — с какого расстояния их чакру видно тебе на виду и сквозь стену, сколько до них и видно ли сейчас.
- Технику можно напитать сверх обычного максимума — насколько хватает умения: предел — обычный × рост по контролю (×1 у новичка, ×2 у Санина, ×10 у Бога шиноби, между ними плавно). Сверх максимума каждая капля даёт меньше: урон растёт как корень из перелива, размер — в степени 0,3 (×10 чакры ≈ ×3,2 урона и ×2 размера), размер не больше ×2,5. Техника рангом выше на ту же чакру по-прежнему выгоднее. Огненный шар, Великий порыв, Земляная стена, Удар молнии и Туман; мерцание, подмена и клоны не растут. Глухой звук отмечает миг, когда влив пошёл сверх обычного максимума. Серверный конфиг: overfillDamageExp, overfillSizeExp.
- Горящие Шаринган и Бьякуган жгут Птицу: полной точки хватает на 3 минуты у новичка, 5 у Генина, 8 у Чунина, 12 у Джонина, 18 у Санина, 30 у Бога, сколько бы печатей ни было. Серверный конфиг: eyesMinutesLeast, eyesMinutesMost.
- Рывок к подсвеченному врагу, перед ним или за спину, требует чакры в Птице (6) и тратит её. Без неё рывка нет: значок Птицы на схеме мигает красным, и Ctrl + прыжок больше не уносит вместо этого прямо во врага. Удару насквозь Кабаном Птица по-прежнему не нужна. Исключение, как раньше, — только что брошенный захватом враг.
- Сильного рывка в воздухе (R) с пустым Тигром больше нет. Любое новое значение ног от сервера стирало только что потраченное, и пустой Тигр у тебя снова казался полным; к тому же один Тигр стоит ×1,3, а клиент этого не учитывал. Теперь клиент ждёт, пока сервер подтвердит расход. Мало чакры — слабый рывок, нет чакры — нет рывка.
- Стоя на стене: Shift + ПКМ по блоку, на котором стоишь (или по соседнему в той же стене в пределах руки), — зацеп за него, как обычный зацеп Shift: без Обезьяны через полсекунды соскальзываешь, с ней висишь. ПКМ при этом ничего не ставит, не ест и кунай не бросает. Shift на стене по-прежнему не даёт перейти на другую плоскость. Значок Shift у прицела это показывает.
- Ползунок чакры больше не крутится медленнее при быстром вращении: раньше он глотал все щелчки в ту же сторону в пределах 60 мс. Теперь гасится только дубль одного щелчка; медленный щелчок — по-прежнему ровно одно деление.
- Для разработки: /dev chakra (вкл/выкл) показывает вживую инь и ян с пределами, каждую точку стойки (заряд / вместимость / %), ладонь и оружие, влив в технику (влито / обычный max / нынешний предел / множители урона и размера) и расход в секунду. Работает вместе с /dev sense.## 0.9.0.16-alpha
**EN**
- The Tiger is for movement only now: it no longer adds to melee damage, alone or together with other seals (it used to give up to +20%), and a strike no longer spends leg chakra on that bonus. Dashes, R in the air and full speed at once are unchanged. The Boar's piercing strike, the hand shroud and the strike from a leap work as before. The Tiger description in the guide no longer promises a stronger strike.
- Chakra seen through walls with the Bird is easier to see: 0.40 of the drawing instead of 0.25 (0.9.0.14 halved it twice). Players and mobs alike. Chakra in plain view stays as it was. Client config spotWallAlpha.

**RU**
- Тигр теперь только для движения: к урону удара вблизи он больше ничего не прибавляет, ни один, ни в связке с другими печатями (было до +20%), и удар больше не тратит на это чакру ног. Рывки, R в воздухе и сразу полная скорость остались. Удар насквозь Кабана, покров рук и удар с налёта работают как раньше. В справке у Тигра больше нет обещания сильного удара.
- Чакру за стенами с Птицей видно лучше: 0,40 от рисунка вместо 0,25 (в 0.9.0.14 её дважды приглушили). Одинаково у игроков и мобов. Чакра на виду осталась как была. Конфиг клиента spotWallAlpha.
## 0.9.0.15-alpha

**EN**
- A lone Tiger in the stance now charges the legs to the full point. With more stance places the Tiger point holds more, but R poured only up to the old base amount: about 27% of the point for a God of Shinobi and 36% for a Sannin. Now a lone Tiger fills like any stance: to the full point, and holding R past full starts the overload. A full point takes longer to fill and costs more, but holds that much more chakra.
- The rebound on water when you release R with too much chakra in the legs now counts from the real Tiger capacity, so it does not fire early with a fuller Tiger. The overflow hum and aura also wait for the full Tiger point.
- Ox hearts now actually appear. The game cut the extra hearts down to zero (a player has no room for absorption without a golden apple), so there were none, and every second the Ox spent its charge as if they had been knocked off. Now they show on top of a golden apple, and the Ox charge goes only when a hit takes hearts off.
- Course gates no longer hide water, ice and stained glass behind their zone. The see-through zone wrote depth and cut away everything translucent behind it. The same fix for the jump target highlight. Colour, transparency and when the zone shows are unchanged.

**RU**
- Один Тигр в стойке теперь заряжает ноги до полной точки. С местами стойки точка Тигра вмещает больше, но R лил только до старой базовой вместимости: у Бога шиноби примерно на 27% точки, у Санина на 36%. Теперь один Тигр наполняется, как любая стойка: до полной точки, а если держать R дальше, начинается перегруз. До полной дольше и дороже, но и чакры в ногах столько же больше.
- Отскок на воде, когда отпускаешь R с перебором чакры в ногах, теперь считается от настоящей вместимости Тигра и не срабатывает раньше времени. Гул и аура «полно» тоже ждут полной точки Тигра.
- Сердца Быка теперь правда появляются. Игра срезала дополнительные сердца до нуля (у игрока без золотого яблока нет под них места), поэтому их не было, а заряд Быка каждую секунду уходил, будто их сбили. Теперь они видны и поверх золотого яблока, а заряд Быка уходит, только когда удар сбивает сердца.
- Ворота трассы больше не прячут воду, лёд и цветное стекло за своей зоной. Полупрозрачная зона писала глубину и отрезала всё прозрачное позади неё. То же исправлено у подсветки цели прыжка. Цвет, прозрачность и когда зону видно — как раньше.
## 0.9.0.14-alpha

**EN**
- Fast running now narrows the screen with the same cinema bars as a fast jump, stronger the faster you run. The old darkening of the edges while running is gone.
- Ice no longer acts like water. Ice over water (ice, packed, blue and frosted) used to be taken for open water: wakes, waves, splashes and foam plumes on ice. Now they only appear on open water; water next to ice works as before. The slide on ice instead of the roll stays as it is.
- Chakra spots inside the body (seen with the Bird) are half as opaque, and the white core is a third dimmer again. Shapes and colours are unchanged. Client config spotAlpha (0.1–1, default 0.5).
- Chakra into a technique is on R by default now, the same key as charging the points: with a technique folded, R feeds the technique, otherwise the points. If your technique key was still the old default (mouse button 5), it moves to R once; a key you picked yourself stays.
- Kunai ricochet behind cover now reaches mobs too, not only players. Same rules: Sannin mastery, Shift held, at least two kunai, the target hidden behind a wall and its chakra visible to you (Bird in the eyes, within sensing range). Your own clones and tamed animals are skipped; at most the 16 nearest mobs within 32 blocks are checked.
- Running on a wall with the Horse in the stance now shows the arms-back pose. The pose waited for leg chakra, while the run itself is paid from the Horse point, so with the Horse it never came.

**RU**
- Быстрый бег теперь сужает экран теми же полосами, что быстрый прыжок, тем сильнее, чем быстрее бежишь. Прежнее затемнение краёв на бегу убрано.
- Лёд больше не ведёт себя как вода. Лёд поверх воды (обычный, плотный, синий и морозный) принимался за открытую воду: след, волны, брызги и столбы пены на льду. Теперь они только на открытой воде; вода рядом со льдом работает как раньше. Слайд на льду вместо кувырка остался как был.
- Пятна чакры в теле (видны с Птицей) вдвое прозрачнее, а белое ядро — ещё на треть слабее. Форма и цвет те же. Конфиг клиента spotAlpha (0,1–1, по умолчанию 0,5).
- Влив чакры в технику по умолчанию на R, на той же клавише, что заряд точек: сложена техника — R вливает в неё, иначе в точки. Если клавиша техники у тебя стояла по старому умолчанию (мышь 5), она один раз переедет на R; клавишу, выбранную тобой, мод не трогает.
- Рикошет куная за укрытие теперь достаёт и мобов, а не только игроков. Правила те же: мастерство Санина, зажатый Shift, минимум два куная, цель за стеной и её чакра видна тебе (Птица в глазах, в радиусе чутья). Свои клоны и прирученные животные не в счёт; проверяются не больше 16 ближайших мобов в 32 блоках.
- Бег по стене с Лошадью в стойке теперь с позой «руки назад». Поза ждала чакру в ногах, а бег с Лошадью платится из её точки, поэтому с Лошадью позы не было.
## 0.9.0.13-alpha

**EN**
- Update the client and the server together: this version adds new network messages.
- New chakra particles from the artist: torn scraps instead of flat squares. In meditation they flow into the body, while you feed a technique they flow into the hands, and on release they burst outward and crumble. Only you see your own seal charging. They are cheap to draw: at most 48 at once, none off-screen, coarser far away.
- Hand shroud (the chakra glove on the hand) appears only when there is a lot of chakra in the hand: from the moment the hand point on the body chart has grown to fill its whole frame (no black edge left). It goes out a little below that, so it does not flicker. The charge, strikes, kunai and hanging work as before without it.
- On the body chart every point now grows to its full frame at 80% charge and turns light blue when full, the same moment the hand shroud lights.
- Who can use the shroud: before Genin, nobody; a Genin only with the Dragon in the stance, or with the Tiger as the only seal besides the Monkey; from Chunin on, always. Everyone sees the same, because the server decides.
- Mastery (control) makes the shroud brighter and a strike with it stronger: the chakra part of a bare-hand strike is ×1 for a Genin, ×1.06 for a Chunin, ×1.19 for a Sannin and ×1.25 for a God of Shinobi. Without the shroud strikes are as before. Server config shroudHitMost.
- First person: both hands with a shroud glow now, not only the leading one. While running with the arms back, the leading hand of the body is shown (there used to be no right hand at all). There is always exactly one leading hand in view.
- Over-the-shoulder camera while running near walls: you no longer see through the wall. Running widens the field of view and the camera sways, and the edge of the view went into the wall beside you. Now the camera keeps the whole near edge of the view out of blocks at the current field of view, and steps away from the wall if it has to.

**RU**
- Клиент и сервер обновлять вместе: в этой версии новые сетевые сообщения.
- Новые частицы чакры от художника: рваные клочья вместо плоских квадратов. В медитации стягиваются к телу, при вливании в технику — к рукам, при выплеске разлетаются и рассыпаются. Свою зарядку печати видишь только ты. Рисуются дёшево: не больше 48 сразу, вне кадра не рисуются, вдали проще.
- Покров на руке (перчатка чакры) появляется, только когда чакры в руке много: с того момента, как точка руки на схеме тела выросла на всю рамку и чёрного края не видно. Гаснет чуть ниже, чтобы не мигал. Заряд, удары, кунай и вис без покрова работают как раньше.
- На схеме тела точки теперь дорастают до всей рамки на 80% заряда, а полная точка светлая. Это тот же момент, когда загорается покров на руке.
- Кому доступен покров: до Генина — никому; Генину — только с Драконом в стойке или когда Тигр — единственная печать, кроме Обезьяны; с Чунина — всегда. Решает сервер, поэтому все видят одинаково.
- Мастерство (контроль) делает покров ярче, а удар им сильнее: часть удара голой рукой от чакры ×1 у Генина, ×1,06 у Чунина, ×1,19 у Санина и ×1,25 у Бога шиноби. Без покрова удары как раньше. Конфиг сервера shroudHitMost.
- От первого лица с покровом светятся обе руки, а не только ведущая. На бегу с руками назад теперь видна ведущая рука тела (раньше правой руки не было совсем). Ведущая рука в кадре всегда одна.
- Камера из-за плеча на бегу у стен: стену больше не видно насквозь. На бегу растёт угол обзора и камера покачивается, и край картинки заходил в стену рядом. Теперь камера держит весь ближний край картинки вне блоков при нынешнем угле обзора и, если надо, отходит от стены.
## 0.9.0.12-alpha

**EN**
- Over-the-shoulder camera no longer jitters at walls. It used to jump every frame between three fixed spots (shoulder, half-shoulder, straight behind), and its turn depended on its spot while the spot depended on its turn. Now there is one smooth offset: it moves in toward a wall at once, so it never goes into blocks, and eases back out. It also looks no closer than a few blocks ahead, with that distance changing smoothly. Looking straight down or up no longer spins the picture.
- On a wall, standing at the corner of a small face (for example a one-block-high block next to another wall, reached by running along the wall), you could not walk any more: only Space got you off. The "stand at the edge" press replaced your movement. Now you can walk while you still touch the face: back onto it or along its edge.
- Lighter jump and dash aim while Shift or Ctrl is held. The highlight now only checks whether the block under the crosshair can be reached at its height and distance, without testing the whole arc for obstacles. The exact arc is searched once, when you press Space; if none is found, you get the usual jump or dash that way. The ghost flight is worked out only when it is drawn (Bird in the stance and the ghost aim on) and not on every tick. With "Ghost aim" off in the mod menu, nothing is calculated at all. Measured with Ctrl held: 0.5 → 0.08 ms per tick, the worst tick 3.1 → 0.2 ms.
- Aim range: blocks up to 48 away (was 24) can be aimed at, still only as far as your chakra and portion reach. Setting aimRange in the client config file (config/chakrajutsu-client.toml).
- Test builds made outside the release folder no longer land in the Modrinth profile, and a build no longer leaves a "jar + jar.disabled" pair with the same name, which Modrinth refused.

**RU**
- Камера из-за плеча больше не дёргается у стен. Раньше она каждый кадр прыгала между тремя местами (плечо, полплеча, прямо сзади), а её поворот зависел от места, место — от поворота. Теперь смещение одно и плавное: к стене камера подходит сразу, в блоки не заходит, а отходит плавно. Смотрит она не ближе нескольких блоков вперёд, и эта даль тоже меняется плавно. Взгляд прямо вниз или вверх больше не крутит картинку.
- На стене у угла маленькой грани (например, блок высотой в блок рядом с другой стеной, куда добежал по стене) нельзя было ходить, сходил только пробел: «стою у края» подменяло движение прижимом. Теперь ходить можно, пока касаешься грани: обратно на неё или вдоль края.
- Прицел прыжка и рывка с зажатым Shift или Ctrl стал легче. Подсветка проверяет только, допрыгнуть ли до блока под прицелом на такую высоту и даль, без проверки всей дуги на препятствия. Точную дугу ищут один раз, по нажатию пробела; не нашлась — обычный прыжок или рывок в ту сторону. Полёт призрака считается, только когда его рисуют (Птица в стойке и включённый призрачный прицел), и не каждый тик. Если в меню мода выключить «Призрачный прицел», не считается ничего. Замер с зажатым Ctrl: 0,5 → 0,08 мс на тик, худший тик 3,1 → 0,2 мс.
- Дальность прицела: целиться можно в блоки до 48 (было 24), но по-прежнему только докуда хватает чакры и порции. Настройка aimRange в файле настроек клиента (config/chakrajutsu-client.toml).
- Пробные сборки не из папки выпуска больше не попадают в профиль Modrinth, и сборка больше не оставляет пару «jar + jar.disabled» с одним именем, на которую ругался Modrinth.
## 0.9.0.11-alpha

**EN**
- Over-the-shoulder camera: F5 now also has a view from over the shoulder, after the usual view from behind (first person → behind → over the shoulder → front). The camera sits beside and behind the shoulder and never goes into blocks; with a wall right at the shoulder it moves closer to the middle instead of pressing against the head. It looks at the point the character looks at, so the crosshair (now shown in this view) matches where kunai, dashes and strikes go. Works on walls and ceilings. Mod menu, "Screen" tab: "Over-the-shoulder view (F5)" and "Over the left shoulder".
- Every mob has a small chakra reserve, smaller than a novice's: as much as its max health, at most 40; bosses (wither, ender dragon, warden, elder guardian) up to 250. Numbers in the server config (mobChakraPerHealth, mobChakraMost, bossChakraMost). It is not stored or sent over the network, so many mobs cost nothing.
- With the Bird in the stance you see a dim chakra spot in the middle of a mob: in your sense range and where you look; through walls only close and only with chakra in your eyes, as with players.

**RU**
- Камера из-за плеча: на F5 появился вид из-за плеча, после обычного вида сзади (от первого лица → сзади → из-за плеча → спереди). Камера стоит сбоку и сзади и в блоки не заходит; если у плеча стена, камера сдвигается ближе к середине, а не прижимается к голове. Смотрит она туда же, куда персонаж, поэтому прицел (в этом виде он теперь виден) показывает, куда полетят кунай, рывок и удар. Работает на стенах и потолке. Меню мода, вкладка «Экран»: «Вид из-за плеча (F5)» и «Из-за левого плеча».
- У каждого моба есть небольшой запас чакры, меньше, чем у новичка: сколько у него здоровья, но не больше 40; у боссов (иссушитель, дракон Края, хранитель, древний страж) до 250. Числа — в конфиге сервера (mobChakraPerHealth, mobChakraMost, bossChakraMost). Запас нигде не хранится и не пересылается по сети, так что много мобов ничего не стоят.
- С Птицей в стойке у моба видно тусклое пятно чакры в середине тела: в радиусе чутья и там, куда смотришь; сквозь стены — только вблизи и только с чакрой в глазах, как у игроков.
## 0.9.0.10-alpha

**EN**
- Fewer stutters: the ghost-aim preview (Shift jump, Ctrl dash, kunai) no longer searches every possible arc each tick. It checks at most a fixed number of path steps per tick and does not search again while the player, the view and the chakra stay put. The jump itself on the key press still searches fully, so where you land does not change; only a far target may show a moment later.
- Walking on a wall or ceiling past an edge where there is no face to turn onto, the character no longer drifts away: sideways over the top of a slab (Ctrl from a ledge grab, then up past the top with Shift held) or up into the sky at a ceiling corner. The "stand at the edge" press pushed into a face that was no longer there. Now the character steps back onto the face, or lets go and falls if there is none nearby.
- Update the client and the server together: this version adds new network messages.
- New water from the artist: splashes from steps and running, water walls at speed, a 3–10 block slide wave, a water wall on impact, columns about 10 blocks high at top speed and a wave on a sudden stop. Can be turned off in the mod settings.
- Chakra flashes when it works: Dog shield where it was hit, Ox shroud, jump push, Boar pierce, Snake footprints on walls and water. Bird makes the eyes glow blue.
- The wave of a sudden stop on water really pushes those in front of you back (no damage; closer ones harder). Strength in the server config (brakeWavePush).
- Sliding on water is very fast: much faster than on the ground and keeps its speed longer (config waterSlideMost, waterSlideBoost, waterSlideKeep).
- A charged Rat in the stance hides your Snake footprints.
- Other players see the Boar wedge from the very start of your strike-through dash, not only on the hit.
- Horse and Tiger together in the stance make running much faster: a little at the usual portion, up to twice as fast with the portion slider all the way up. Tiger or Horse alone run as before. Config horseTigerRunLeast / horseTigerRunMost.
- With Horse and Tiger a God of Shinobi now runs clearly faster than a Sannin.
- Foam columns behind you and the highest slide wave now start at 1.32 blocks per tick, reached by running fast with Horse and Tiger.
- A long flight (launched high into the air) keeps the flight pose until you land; after about 3.5 s it used to switch to walking in mid-air. Others see it too.
- First person: stuck arrows and bee stingers are no longer drawn on your own body (in third person and for others they stay). Both charged hands now show the palm chakra, not only the leading one.
- Meditation: the palm chakra sits on the hands folded in the seal, and the chakra of the legs on the crossed legs. Before, the gloves glowed at the hips and the leg chakra sank under the seat (under the water when sitting on it).
- Own body on a wall: looking straight at the wall no longer spins the body under the camera, and on the turn from the wall in front (2) to the side wall (4) it no longer jumps or passes through the camera. The body took its turn from the world view angles, which lose the turn when you look straight at the wall; now it uses the camera's own angles on the wall.

**RU**
- Меньше подвисаний: подсветка призрачного прицела (прыжок Shift, рывок Ctrl, кунай) больше не перебирает каждый тик все возможные дуги. За тик проверяется не больше заданного числа шагов пути, и пока персонаж, взгляд и чакра на месте, поиск не повторяется. Сам прыжок по нажатию ищет полностью, так что куда приземлишься — не меняется; дальняя цель может подсветиться на миг позже.
- Ходьба по стене и потолку: за краем, где перейти некуда, персонажа больше не уносит — ни вбок над верхом плиты (Ctrl с зацепа за край, потом вверх выше верха с зажатым Shift), ни вверх в небо у угла потолка. «Стою у края» прижимало к грани, которой там уже не было. Теперь персонаж шагает обратно на грань, а если её рядом нет — отпускает и падает.
- Клиент и сервер обновлять вместе: в этой версии новые сетевые сообщения.
- Новая вода от художника: брызги от шага и бега, стены воды на скорости, волна слайда 3–10 блоков, стена воды при влёте, столбы около 10 блоков на предельной скорости и волна при резкой остановке. Выключается в настройках мода.
- Чакра вспыхивает, когда срабатывает: щит Собаки в месте удара, покров Быка, толчок прыжка, удар Кабана насквозь, следы Змеи на стене и воде. У Птицы глаза светятся синим.
- Волна при резкой остановке на воде и правда отталкивает тех, кто впереди (без урона, ближних сильнее). Сила — в конфиге сервера (brakeWavePush).
- Слайд по воде очень быстрый: намного быстрее, чем по земле, и дольше держит скорость (конфиг waterSlideMost, waterSlideBoost, waterSlideKeep).
- Заряженная Крыса в стойке прячет твои следы Змеи.
- Другие игроки видят клин Кабана с самого начала твоего рывка насквозь, а не только в момент удара.
- Лошадь и Тигр вместе в стойке сильно ускоряют бег: на обычной порции немного, с выкрученным до конца ползунком порции — до двух раз. Один Тигр или одна Лошадь — как раньше. Конфиг horseTigerRunLeast / horseTigerRunMost.
- Бог шиноби с Лошадью и Тигром бежит заметно быстрее Санина.
- Столбы пены за спиной и самая высокая волна слайда появляются с 1,32 блока за тик, их даёт быстрый бег с Лошадью и Тигром.
- Долгий полёт (запуск высоко в воздух) держит позу полёта до приземления; раньше примерно через 3,5 с она сменялась ходьбой прямо в воздухе. Это видят и другие.
- От первого лица: застрявшие стрелы и жала пчёл на своём теле больше не рисуются (в третьем лице и у других — остаются). Заряд ладони виден на обеих руках, а не только на ведущей.
- Медитация: чакра ладоней — на руках, сложенных в печать, чакра ног — на скрещённых ногах. Раньше перчатки светились у бёдер, а чакра ног уходила под сиденье (сидя на воде — под воду).
- Своё тело на стене: если смотришь прямо в стену, тело под камерой больше не разворачивает, а на переходе со стены перед собой (2) на боковую (4) оно не прыгает и не проходит сквозь камеру. Поворот тела брался из мировых углов взгляда, а они теряют его, когда смотришь прямо в стену; теперь на стене берутся углы самой камеры.
## 0.9.0.9-alpha

**EN**
- A thrown charged kunai shows its chakra sheath again, in flight and stuck, fading over about 10 s. Its brightness was taken from the charge after the kunai had already turned it into speed (zero), so in 0.9.0.8 the sheath faded from nothing.
- During a Shift jump to the ghost aim you can dash in the air (R) or dash to a kunai (Ctrl + jump): the dash breaks the jump. Before, control came back only on landing. Dashes to a target or a kunai and tempo hops are not interrupted.
- First person: the body is moved further back while it spins and also while it leans hard (dive, flying fist first); it moves back at once and returns smoothly.
- Chakra spots seen with Bird are 30% smaller.

**RU**
- Брошенный заряженный кунай снова показывает покров чакры — в полёте и воткнутым, — он гаснет примерно за 10 с. Яркость бралась из заряда уже после того, как кунай перевёл его в скорость (там 0), поэтому в 0.9.0.8 покров гас «из ничего».
- Во время прыжка Shift к призрачному прицелу можно сделать рывок в воздухе (R) или рывок к кунаю (Ctrl + прыжок): рывок прерывает прыжок. Раньше управление возвращалось только на земле. Рывки к цели, к кунаю и отскоки темпа не прерываются.
- От первого лица: тело отодвигается дальше, пока крутится и пока сильно наклонено (нырок, полёт кулаком вперёд); уходит назад сразу, возвращается плавно.
- Пятна чакры, видимые с Птицей, на 30% меньше.
## 0.9.0.8-alpha

**EN**
- Strike through (Tiger + charged Boar): LMB at a target in dash reach hits it and you fly straight through, keeping your speed, on the ground and in the air. No eye chakra needed; Bird in the stance only makes the reach longer. If a block stands right behind the target, you stop in front of it as before. Without Boar the dash strike is unchanged.
- Boar's old "ram" (extra damage and knockback on every close hit) is replaced by the strike through: Boar's power and its portion now go only into that strike.
- Air dash dots under the crosshair are all empty without a charged Tiger in the stance (there are no air dashes then).
- Horse alone: chakra jumps speed you up only forward; the height stays that of a plain jump. A block in the way is flown over by the usual obstacle lift, so tempo is not broken.
- First person: while the body spins (flips, the spinning 5th air dash and other dashes with a turn) it is moved a bit further back from the camera, so the shoulders and legs no longer pass through the view. The usual view, looking down included, is unchanged.
- A charged kunai keeps its chakra sheath after the throw, in flight and stuck in a block, and it fades out smoothly over about 10 s (server config kunaiGlowSeconds). Looks only: damage and charge are unchanged.
- Chakra shroud around the body comes only from Ox now. Any other charged seal no longer makes you glow; the glove on the palm stays, and Monkey now shows it on both hands.
- Bird in the stance shows charged chakra inside other players (and yourself in third person) as blurred pixel spots where it is gathered: brighter with more charge, trembling while it is being filled. Seeing through walls still needs chakra in the eyes.
- The high-speed look (drop, bullet, streaks) no longer needs the shroud: it appears when you speed up on leg chakra.

**RU**
- Удар насквозь (Тигр + заряженный Кабан): ЛКМ по цели в дальности рывка бьёт её, и ты пролетаешь прямо сквозь неё, не теряя скорости, — и с земли, и в воздухе. Чакра в глазах не нужна; Птица в стойке только удлиняет рывок. Если сразу за целью блок — встаёшь перед ней, как раньше. Без Кабана рывок с ударом прежний.
- Прежний «таран» Кабана (прибавка урона и отбрасывание на каждый удар вблизи) заменён ударом насквозь: сила Кабана и его порция теперь уходят только в этот удар.
- Точки воздушных рывков под прицелом все пустые, если в стойке нет заряженного Тигра (рывков в воздухе тогда и нет).
- Одна Лошадь: прыжки на чакре разгоняют только вперёд, высота — как у обычного прыжка. Блок на пути облетается обычным подъёмом над препятствиями, темп не сбивается.
- От первого лица: пока тело крутится (сальто, вращение пятого рывка в воздухе и другие рывки с поворотом), оно чуть дальше отодвинуто от камеры — плечи и ноги больше не лезут в кадр. Обычный вид, и взгляд вниз тоже, не изменился.
- Заряженный кунай после броска сохраняет покров чакры — в полёте и воткнутым в блок, — и он плавно гаснет примерно за 10 с (серверный конфиг kunaiGlowSeconds). Только вид: урон и заряд не изменились.
- Покров чакры вокруг тела теперь даёт только Бык. От остальных заряженных печатей игрок больше не светится; перчатка на ладони осталась, и у Обезьяны она теперь на обеих руках.
- Птица в стойке показывает заряженную чакру внутри других игроков (и в себе от третьего лица) размытыми пиксельными пятнами там, где она собрана: больше заряд — ярче, пока копится — дрожит. Сквозь стены по-прежнему видно только с чакрой в глазах.
- Вид на большой скорости (капля, пуля, полосы) больше не требует покрова: он появляется при разгоне на чакре ног.

## 0.9.0.7-alpha

**EN**
- Hanging on one hand redone by the approved scheme: the hand holds one point G and the arm is straight up to it; the holding shoulder is under G and the body turns around it (right under the grip at 90°, back to the wall at 180°). Past 180° the other hand takes over without a jump. On a 1×1 trunk the grip stays on the face.
- Monkey: hanging on a wall or ceiling costs 5 times less palm chakra (server config monkeyHangCost, 0.2). On a full palm a novice hangs about 25 s instead of 5, the best agility and strength about 75 s instead of 15.
- Charging a kunai (RMB on Monkey) draws chakra from the palm first: the palm empties by as much as the kunai gets. Throwing a charged kunai does not spend the palm again. While the kunai is charged, the chakra glove is not drawn over it, so no three layers on the hand.
- The old flat blue squares around the body while pouring chakra are gone.
- Running along a side wall with Ctrl no longer climbs onto the ceiling by itself: wall → ceiling only when you move clearly upward (wallTurnAngle, like the turn to a side wall).
- A dash to a kunai never deals fall damage — from the ground, from a wall, or when the kunai is far below. Fall distance is also not counted while on a wall, ceiling or in a grab.
- Horse alone with R held: jumps on the run with Ctrl or Shift keep accelerating on heart chakra past tempo up to the Tiger limit, as in 0.9.0.2. Without R the tempo hop stays free and keeps 95% of the speed.
- Jump out of a slide (during it and 0.3 s after): +25% height and +35% forward speed, never faster than the fastest slide (server config slideJumpHigher, slideJumpFarther, slideJumpTicks).
- Chakra shroud at high speed: a drop that sharpens into a bullet, pixel streaks, and one shock wave at the limit.

**RU**
- Вис на одной руке переделан по одобренной схеме: кисть держит одну точку G, рука прямая до неё; держащее плечо под G, тело поворачивается вокруг него (на 90° прямо под хватом, на 180° спиной к стене). За 180° хват без скачка берёт другая рука. На стволе 1×1 хват остаётся на грани.
- Обезьяна: вис на стене и потолке тратит чакру ладони в 5 раз меньше (серверный конфиг monkeyHangCost, 0,2). На полной ладони новичок висит около 25 с вместо 5, лучшая ловкость и сила — около 75 с вместо 15.
- Зарядка куная (ПКМ на Обезьяне) сначала забирает чакру из ладони: ладонь пустеет на столько же, на сколько заряжается кунай. Бросок заряженного куная ладонь второй раз не тратит. Пока кунай заряжен, перчатка чакры поверх него не рисуется — трёх слоёв на руке больше нет.
- Убраны старые плоские голубые квадраты вокруг тела при вливании чакры.
- Бег вдоль боковой стены с Ctrl больше не затягивает на потолок: со стены на потолок — только если явно идёшь вверх (wallTurnAngle, как переход на боковую стену).
- Рывок к кунаю никогда не даёт урона от падения — с земли, со стены и к кунаю далеко внизу. На стене, потолке и в зацепе падение тоже не копится.
- Одна Лошадь с зажатой R: прыжки на бегу с Ctrl или Shift разгоняют на чакре сердца дальше темпа, до предела Тигра, как в 0.9.0.2. Без R отскок темпа по-прежнему бесплатный и держит 95% скорости.
- Прыжок из подката (во время него и 0,3 с после): +25% высоты и +35% скорости вперёд, но не быстрее самого быстрого подката (серверный конфиг slideJumpHigher, slideJumpFarther, slideJumpTicks).
- Покров чакры на большой скорости: капля, которая заостряется в пулю, пиксельные полосы и одна ударная волна на пределе.
## 0.9.0.6-alpha

**EN**
- A thrown kunai faster than vanilla allows (Monkey with a portion above ×1, a charged weapon) now flies where you aim on screen too. Vanilla sends at most 3.9 blocks per tick on each axis, so the client drew the kunai along a clipped, bent path and the server then moved it into the target; now the full speed is sent separately.
- Throwing a kunai with Monkey in the stance spends chakra from the palm: one portion by the slider (everything at "pour out all"). The speed-up follows what was in the palm; an empty palm gives a plain throw.
- The portion slider also sets how fast R pours chakra into the points: above the usual portion faster (up to ×2), below it slower (down to ×0.25), the usual as before (server config: fillByPortion, fillPaceLeast, fillPaceMost).
- One wheel click moves the slider exactly one step. Mice with smooth or high-resolution scrolling send several events (or a delta of 2) per click, and each moved the slider.
- First person: the hands are seen folding God-level seals too (they are folded without hands, so before nothing was seen). Other players still do not see them.
- Hanging on one hand: the hand holds one point on the wall and does not twist around itself; the body moves around it — right under the grip at 90°, half a shoulder width to the side at 180° (looks only, the hitbox stays).
- Meditation help: a mouse cursor appears; pointing at a point of the big body scheme highlights it and its seal's line, pointing at a line highlights its point. Every seal's line now says where its point is.
- Chakra shroud redrawn: blue chakra made of solid pixels with a bright rim and a stepped glow. The element is told by the shape, and only the accent is coloured: fire tongues, a water swirl, wind rings, thin lightning arcs, a stone shell that cracks with amber light. The shroud is carried by your real movement: it drifts sideways with a trail and torn-off pieces when you strafe and stretches like a candle flame when you run, jump or fall.
- Charged kunai: a thin rim of chakra along the blade; from 80% charge it swells into a full sheath. Wind grows a blade from the tip, and a thrown kunai leaves a light trail.
- Charged hand (Monkey): a chakra glove around the hand instead of a shroud on the whole body, in first and third person. The element is now visible on the hand.

**RU**
- Брошенный кунай быстрее, чем позволяет ваниль (Обезьяна с порцией выше ×1, заряженное оружие), теперь и на экране летит туда, куда целишься. Ваниль передаёт не больше 3,9 блока за тик по каждой оси, поэтому клиент рисовал кунай по урезанному, кривому пути, а сервер потом переставлял его в цель; теперь полная скорость передаётся отдельно.
- Бросок куная с Обезьяной в стойке тратит чакру из ладони: одну порцию по ползунку (при «выплеснуть всё» — всё). Ускорение — по тому, что было в ладони; пустая ладонь — обычный бросок.
- Ползунок порции задаёт и скорость вливания в точки на R: выше обычной — быстрее (до ×2), ниже — медленнее (до ×0,25), обычная — как было (серверный конфиг: fillByPortion, fillPaceLeast, fillPaceMost).
- Один щелчок колеса двигает ползунок ровно на одно деление. Мыши с плавной или высокоточной прокруткой шлют на щелчок несколько событий (или delta 2), и каждое двигало ползунок.
- Первое лицо: руки видно и при печатях уровня Бога (они складываются без рук, и раньше не было видно ничего). Другим игрокам они по-прежнему не видны.
- Вис на одной руке: кисть держит одну точку на стене и не крутится вокруг себя; тело ходит вокруг неё — на 90° прямо под хватом, на 180° на полширины плеч вбок (только вид, хитбокс на месте).
- Справка в медитации: появляется курсор; наводишь на точку крупной схемы тела — подсвечиваются она и строка её печати, наводишь на строку — её точка. В строке каждой печати теперь написано, где её точка.
- Покров чакры нарисован заново: синяя чакра из сплошных пикселей со светлой кромкой и ступенчатым сиянием. Стихия видна по форме, цветной только акцент: язычки огня, завиток воды, кольца ветра, тонкие дуги молнии, каменная оболочка, которая лопается с янтарным светом. Покров сносит настоящим движением: при ходьбе вбок тянется след и отрываются куски, на бегу, в прыжке и падении чакра вытягивается, как пламя свечи.
- Заряженный кунай: тонкая кромка чакры по лезвию, с 80% заряда она раздувается в полный чехол. У ветра из острия растёт клинок, за брошенным кунаем тянется светлый след.
- Заряженная рука (Обезьяна): перчатка чакры вокруг кисти вместо покрова на всём теле, от первого и третьего лица. Теперь на руке видно стихию.

## 0.9.0.5-alpha

**EN**
- Kunai and Kiriko kunai in first person are held as before 0.9.0 again (the vanilla held-item position). In third person the grip by the handle stays.

**RU**
- Кунай и кирико-кунай от первого лица снова держатся как до 0.9.0 (ванильное положение предмета в руке). От третьего лица хват за рукоять остаётся.

## 0.9.0.4-alpha

**EN**
- First person, folding seals: the hands are on-screen hands again, fixed in front of the camera like the vanilla hand, and you see them fold every seal. No more doubled hands when the wheel opens and no more both hands vanishing while folding; the body's model arms are hidden at that time.
- First person, hanging on a wall grab: both hands are on-screen hands, the left one an exact mirror of the right.
- Hanging on one hand ("pirate on a mast"): up to 90° from the wall both hands hold; at 90° (looking along the wall) one hand lets go and the body faces the same way; from 90° to 180° the whole body turns together with the head around the holding hand, which reaches to the wall — sideways at 90°, up and back at 180°; just past 180° the holding hand changes. Looking back closer than 70° to the wall — both hands again. Seen in third person and by other players.

**RU**
- Первое лицо, складывание печатей: руки снова экранные, закреплены перед камерой, как ванильная рука, и видно, как они складывают каждую печать. Руки больше не двоятся при открытии колеса и не пропадают обе при складывании; руки модели тела в это время скрыты.
- Первое лицо, вис на зацепе за стену: обе руки экранные, левая — точное зеркало правой.
- Вис на одной руке («пират на мачте»): до 90° от стены держатся обе руки; на 90° (взгляд вдоль стены) одна рука отпускает, и тело смотрит туда же; от 90° до 180° всё тело поворачивается вместе с головой вокруг держащей руки, а она тянется к стене — вбок на 90°, вверх и назад на 180°; чуть за 180° держащая рука меняется. Вернул взгляд ближе 70° к стене — снова обе руки. Видно от 3-го лица и другим игрокам.

## 0.9.0.3-alpha

**EN**
- Portion slider: the biggest portion grows smoothly with control instead of opening at a rank — ×1 for a beginner, about ×1.13 at the Genin mark, ×1.25 at Chunin, ×1.6 at Jonin, ×2 at Sannin. From Sannin towards God of Shinobi the top of the slider keeps growing from ×2 up to the whole charge of the point; at God the top click pours out everything at once, and the slider turns red.
- Tiger in the stance lets anyone, a beginner too, raise the portion up to ×1.25.
- Horse alone: the speed-up per jump follows the size of the portion, not the wheel clicks, so higher control speeds up faster (Chunin +8.75%, Jonin +14%, Sannin and God +20% per jump). Even at the very top it takes at least two jumps after the first one to reach the Tiger's speed.

- Fixed a freeze while walking on walls in tight caves: in some turns between planes the camera got an invalid (NaN) rotation, and the game hung while building the frame. Plane turns are now always valid (also between opposite walls of a narrow tunnel), and if the camera or motion still goes bad, it is reset with a line in the log instead of a freeze.
- First person: while folding seals and hanging on a grab both arms of the body are seen; the vanilla hand is hidden at that time. The rest of the time only the vanilla leading hand, as before.
- Changing the plane on a wall: the body turns at once, without waiting for the mouse to move.
- Shift on a wall: you can walk, but you never step onto another plane (like vanilla Shift at an edge). Before, Shift stopped you altogether.
- Crouching in first person: the body sits further back, so the shoulders no longer cover the view.

**RU**
- Ползунок порции: самая большая порция растёт с контролем плавно, а не открывается на ранге — у новичка ×1, у метки Генина около ×1,13, Чунин ×1,25, Джонин ×1,6, Санин ×2. От Санина к Богу шиноби верх ползунка дальше растёт от ×2 до всего заряда точки; у Бога верхний щелчок выплёскивает всё разом, и ползунок становится красным.
- Тигр в стойке даёт поднять порцию до ×1,25 любому, и новичку тоже.
- Одна Лошадь: прибавка за прыжок идёт от размера порции, а не от щелчков колеса, поэтому с ростом контроля разгон быстрее (Чунин +8,75%, Джонин +14%, Санин и Бог +20% за прыжок). Даже на самом верху до скорости Тигра не меньше двух прыжков после первого.

- Исправлено зависание при ходьбе по стенам в тесной пещере: на некоторых переходах между плоскостями камера получала неверный (NaN) поворот, и игра зависала на построении кадра. Повороты между плоскостями теперь всегда верные (и между противоположными стенами узкого тоннеля), а если камера или движение всё же испортятся, они сбрасываются с записью в лог, без зависания.
- Первое лицо: пока складываешь печати и висишь на зацепе, видны обе руки тела; ванильная рука в это время скрыта. В остальное время — только ванильная ведущая, как было.
- Смена плоскости на стене: тело поворачивается сразу, не дожидаясь движения мыши.
- Shift на стене: ходить можно, но на другую плоскость не переходишь (как ванильный Shift у края). Раньше Shift останавливал совсем.
- Присед от первого лица: тело отодвинуто дальше назад, плечи больше не закрывают обзор.

## 0.9.0.2-alpha

**EN**
- Horse alone (no Tiger) no longer pours chakra into the legs and gives no dashes. Its chakra jumps (Shift or Ctrl + jump) speed up instead: the first one is a plain jump, each next one in a row comes closer to the Tiger's jump by a step that depends on the portion slider — smallest +2%, usual +5%, biggest +20%. From 120% the tempo starts; the top is the Tiger's top speed, and even at the biggest portion it takes at least two jumps after the first (server config: horseStep, horseStepLeast, horseStepMost, horseMinJumps, horseTempoFrom).
- Each such jump spends the Horse point (heart), not the legs: 3 at the usual portion, less or more with the slider (horseHopCost). Keeping the tempo with free bounces costs nothing.
- Builds are kept in DL_NarutoMod/build/libs/0.x/ and go into the Modrinth test profile; older chakrajutsu jars there are switched off (.disabled), not removed.

**RU**
- Одна Лошадь (без Тигра) больше не наливает чакру в ноги и рывков не даёт. Её прыжки на чакре (Shift или Ctrl + прыжок) разгоняются: первый — обычный прыжок, каждый следующий подряд ближе к прыжку Тигра на прибавку, которая зависит от ползунка порции: самая малая +2%, обычная +5%, самая большая +20%. С 120% начинается темп; предел — наибольшая скорость Тигра, и даже на самой большой порции до неё не меньше двух прыжков после первого (серверный конфиг: horseStep, horseStepLeast, horseStepMost, horseMinJumps, horseTempoFrom).
- Каждый такой прыжок тратит точку Лошади (сердце), а не ноги: 3 на обычной порции, меньше или больше по ползунку (horseHopCost). Держать темп бесплатными отскоками ничего не стоит.
- Сборки хранятся в DL_NarutoMod/build/libs/0.x/ и сами ложатся в тестовый профиль Modrinth; прошлые chakrajutsu там выключаются (.disabled), а не удаляются.

## 0.9.0.1-alpha

**EN**
- First person: the leading hand is only the vanilla one (right or left by the "Main Hand" setting), the body model no longer draws a second copy of it. The other arm of the body model still hangs along the body.
- First person: the body is tied to your view, not to the body's turn, so it no longer swims under the camera on the run; while running it is moved back by as much as the run pose leans forward.
- Wall run, inner corner (planes: 1 ceiling, 2 the wall in front — running up, 3 floor, 4 the side wall): you switch from 2 to 4 only when your path turns at least 60° away from straight up the wall. Before, the slightest sideways turn took you onto 4. The angle is in the server config (wallTurnAngle).
- The wall of water after a slide on water is off for now (server config waterWall, off by default) until it is reworked. The slide and the wake stay.

**RU**
- Первое лицо: ведущая рука — только ванильная (правая или левая по настройке «Ведущая рука»), модель тела больше не рисует её копию. Вторая рука модели тела по-прежнему висит вдоль тела.
- Первое лицо: тело привязано к взгляду, а не к повороту тела, и больше не плавает под камерой на бегу; в беге оно отодвинуто назад на столько, на сколько наклоняется поза бега.
- Бег по стене, внутренний угол (плоскости: 1 — потолок, 2 — стена перед тобой, бежишь вверх, 3 — пол, 4 — боковая стена): со 2 на 4 переходишь, только если путь отклонён от «прямо вверх по стене» не меньше чем на 60°. Раньше хватало малейшего поворота вбок. Угол — в серверном конфиге (wallTurnAngle).
- Стена воды после слайда по воде пока выключена (серверный конфиг waterWall, по умолчанию выкл.) до переделки. Слайд и след на воде остаются.

## 0.9.0-alpha

**EN**
- Nature wheel on the left Alt: hold Alt (without the chakra key) and the wheel opens; move the mouse to a nature and let go. You choose it before pouring chakra in. Five natures around the wheel (fire, wind, lightning, earth, water — each one beats the next), plain chakra in the middle. Natures you do not have are dim and can not be chosen; the chosen one has a green ring. Everyone gets one random nature on first joining. The choice does nothing yet. Alt together with the chakra key still sends chakra into the eyes, as before. Operator command: `/chakrajutsu element <players> <fire|wind|lightning|earth|water> on|off`.
- Combat stance, first part. In the open seal wheel a short LMB is the Confrontation seal: the wheel stays open and switches to stance mode (the seals already folded are dropped), then fold the stance seals and let the wheel key go. Another short LMB goes back to techniques. Places in the stance come from control: Academy 2, Genin 3, Chūnin 4, Jōnin 6, Sannin 8, God of Shinobi 12; a repeated seal takes another place and its point will charge twice as strong. Places show as circles in the middle of the wheel; an empty assembly keeps the old stance; by default the stance is one Tiger; it survives death and leaving. Twelve body points are kept as data. Filling the stance and what each seal gives come later. Holding LMB longer still folds the hand chakra seal, as before.
- Seals you know at God of Shinobi level are folded without hands: neither you nor others see the seal pose.
- Genome: innate leanings of a character. On first joining a screen opens: mark up to three preferred genomes out of eight, press Done, and four of them come up (marked ones are three times likelier, not certain); the rest stay off. The world setting `genomeCount` (1–8, in serverconfig) changes how many. An active genome makes its skill grow twice as fast and its weak side twice as slow; starting values and limits are the same for everyone. Volume: chakra volume / control. Weapons: kenjutsu, shuriken, bukijutsu, puppets / ninjutsu. Intellect: all learning ×1.5 / chakra agility. Medicine: medical ninjutsu / genjutsu. Forbidden: juinjutsu / everything else ×0.75. Seals: fūinjutsu and summoning / physical strength. Kekkei genkai and Second nature are placeholders for now: no bonus and no health penalty; the weak side of Second nature (senjutsu) already works. Shown on a Genome tab in the mod menu (temporary). Operator command: `/chakrajutsu genome <players>`, `... <genome> on|off`, `... reset` (the choice screen again), `... kekkei <name|none>`.
- Stance in use. With a stance other than the default single Tiger, R fills the stance: the flow is split between its seals, a repeated seal takes a bigger share, a full or fully wounded point passes its share to the others. Tiger fills at the legs' rate, the rest like the torso; in the air only Tiger, Horse and Snake fill. Tiger, Dog, Monkey and Bird keep chakra in the legs, torso, hand and eyes as before; the other eight have their own points, a repeat gives the point +50% capacity. A point leaks like the eyes when not topped up and empties in two seconds once taken out of the stance.
- What a charged point gives (full charge, weaker with less charge, with a wound of its zone and at 40% while pouring chakra into a technique): Rat hides your chakra from others' sensing by up to 70%. Ox gives up to four golden hearts from its own charge (not on top of a golden apple) and no knockback. Hare doubles the sensing radius. Dragon adds up to 0.15 acting control (not the rank and not the places). Snake pays for water and walls before the legs and stores one dodge after 20 s above half: the next blow misses. Horse pays for running before the legs and halves the tiring. Ram doubles blue chakra recovery. Monkey throws the kunai up to 25% faster. Tiger adds up to 20% to close blows for a little leg chakra, Boar up to 30% and up to 20% more at speed, with stronger knockback. Dog's thorns from Sannin control: 30% of what the shield took goes back to an attacker within five blocks.
- The chosen nature works in charged weapons and charged hand strikes: fire sets alight, water puts out and slows, earth knocks back harder and breaks a raised shield, lightning pierces armour and briefly locks the legs, wind cuts 15% harder and a charged throw flies 15% faster. Techniques and their elements are untouched.
- Placeholder genomes (kekkei genkai, second nature) no longer come up and can not be marked; four come up out of the six working ones. The world setting `genomeStubs` brings them back.
- The separate charging of eyes (Alt + chakra key), torso (Shift + R) and the hand (held LMB in the seal wheel) is gone: Bird, Dog and Monkey in the stance do it, and R fills the stance. Tiger keeps the legs, so the default stance (one Tiger) charges the legs on R and moves as before. Monkey with a weapon in hand charges the weapon and keeps a kunai's charge while it is in hand. The world setting `legacyChargeKeys` (off) brings the old keys back.
- The grey body figure by the chakra orb is replaced by the 12 stance points on a silhouette: brightness is the charge, red is a wound; points outside the stance are barely visible; Ox (the spine, open only from behind) is a ring around Ram; a light line under the feet means Snake's dodge is ready. The old figure is a switch on the Screen tab.
- Wounds of the 12 points. A hit wounds the point it lands on in full, a hit next to it in the same zone wounds the nearest point by 40%; a blow to the body from behind wounds Ox. A wounded point fills slower and its seal is weaker by the same share, a fully wounded one is off until it heals. Old effects follow the points: Monkey — slower seals and hand charging, Tiger — slower running and lower jumps, Dog — more damage to the body. Blows land slightly off where they were aimed (0.18 blocks for a novice, 0.02 for a Sannin of taijutsu), never out of the zone; the defence mark shows where it will really land. Snake's dodge also works against a taijutsu blow.
- `/dev` shows the stance, places, Snake's dodge, the nature, the genome and every seal's charge, capacity, power and point wound.
- Confrontation hand pose: in the stance mode of the seal wheel, before the first seal, both hands stand in front of the chest, fingers up.
- Skipping seals: a technique's seal may be left out if it is conducted in the stance (charged to at least a fifth). The last two seals are always folded, one- and two-seal techniques do not shorten, the full chain always works. How many can be skipped depends on control: none at the Academy, 1 Genin, 2 Chunin, 3 Jonin, 4 Sannin, all for a God. If a short input fits several known techniques, the one used more often wins. In the seal wheel a conducted seal has a faint blue ring; the training hint also accepts the seal after a skippable one. In development a startup check warns if any input fits two techniques (none now).
- Spring: while chakra flows into a technique the stance works at 40%, then comes back within a second. Running, dashes, water and walls are not affected.
- A God-rank seal is folded one-handed without slowing down.
- RMB in the seal wheel with the cursor on Monkey and a weapon in hand closes the wheel without seals; while RMB is held chakra flows into the weapon, and LMB throws a charged kunai. A charged kunai no longer fades in half a second, it holds chakra like any weapon, and goes through half of the target's armour.
- Double S in a taijutsu fight: the second press right after the sweep is a body flicker back that cancels the sweep (if it is no older than half a second). The marks disappear for both, the cooldown comes back, and the fight does not break for 2 seconds while you come back.
- Two auras: you feel someone if the distance is less than your sense plus their chakra aura. Sense is 16 blocks, Hare in the stance widens it up to 64 (half by itself, the rest with the sensing art). The aura is 8–48 blocks by chakra might plus 2 per conducted stance point; Rat hides it. Bird (chakra in the eyes) reads only where you look: charged head, body, arms or legs; with weak sensing (below Genin) only "charged". Others get only these four zones and the aura size, never the list of seals.
- Genomes are mirrored: each of the 8 has a twin with strength and weakness swapped (control + / volume −, health + / kekkei genkai −, natural energy + / second nature −, ninjutsu + / weapons −, chakra agility + / all learning −, genjutsu + / medicine −, all but forbidden learning + / forbidden −, physical strength + / seals −). Both sides of one pair never come together and only one can be marked; 4 still come up, now out of 6 open pairs (the kekkei genkai and second nature pairs are stubs). On the genome screen the pairs stand side by side.
- Tiger and Horse (movement). Chakra jumps work with either. Tiger alone: jumps and dashes at top speed at once, 30% dearer, no tempo; it gives the dashes to an enemy, behind an enemy, to a block and to a kunai, and the R dashes in the air. Horse alone: the tempo — speeding up jump by jump to tempo speed and holding it, bounce windows, carry on landing — but none of those dashes. Both: everything. Neither: plain movement. Horse now pours into the legs like Tiger (one leg pool; with both, Tiger fills it). The default stance (one Tiger) has no tempo now.
- Monkey and the Shift grab: everyone can still hang on a wall or ceiling, but without a charged Monkey you slip off after half a second; with one you hang while the Monkey charge lasts (a full one is about two old grabs).
- No ghost crosshair without a charged Bird in the stance.
- Genome preferences as in the concept: the first marked one is the main one (ringed, twice as likely), up to two more are 1.5 times as likely.
- Seal wheel hints: LMB is now "stance (Confrontation)"; RMB on Monkey with a weapon in hand is "chakra into the weapon".
- `/chakrajutsu element` takes `all` and Russian names (огонь, ветер, молния, земля, вода).
- The nature wheel shows coloured hexagons with a character each: 気 plain chakra, 火 fire, 風 wind, 雷 lightning, 土 earth, 水 water.
- The nature wheel on Alt is a flick menu: hold Alt, flick the mouse towards a nature, let go. Letting go without a flick picks plain chakra (the middle); a flick to a nature you do not have, or leaving the window with Alt+Tab, keeps the choice. The wheel rings in amber what you will get on letting go, the middle too.
- Every technique with a nature needs that nature chosen on Alt before chakra goes in (server config `elementMustMatch`).
- R fills only the Monkey hand, even with a weapon in hand. A weapon is charged only by holding RMB on Monkey in the seal wheel and always takes the nature chosen on Alt. Without Monkey in the stance the wheel says so.
- Stance places are shared between the folded seals by weight, with nothing left over: one Tiger with three places takes all three; Tiger, Tiger, Horse — two thirds and one third. A bigger share holds more and is stronger.
- R plus the mouse wheel sets how much of what the points hold is poured in right now: at the top everything there is goes at once (half full — half spent), then you fill again. How much can be poured at once depends on control and yang energy.
- Yin and yang: blue chakra is now "Yin chakra (spiritual)", red energy "Yang chakra (bodily)", side by side in meditation. Chakra for the stance and techniques is a mix of both, half and half for now (the shares are kept per technique to tune later); when one half runs out no new chakra can be made. 15% of yang is never drawn this way, so mixing does not make you faint.
- The chakra orb has a yin-yang background (blue on the white half, red on the black); the colours visibly flow together while filling.
- Thin chakra lines run from the orb to each stance point while it fills (switch on the Screen tab).
- Meditation shows a temporary guide: what each of the 12 seals gives in the stance (switch on the Screen tab; for the alpha and beta).
- Points that are full take nothing: the flow goes only into the ones that are not. Holding R with every point full overloads: control gives a margin, then the schematic shakes, sparks and a sound warn, points get wounded, and at the very end you explode (deadly or almost, and hurts those around; blocks stay unless `overloadBreaksBlocks`). Let R go and it slowly calms down. All numbers are in the server config.
- Growth to the God of Shinobi: a novice stays as before; chakra limits grow along a curve (Genin ×1.1, Chūnin ×1.25, Jōnin ×1.5, Sannin ×2, God ×10), most of it between Sannin and God. It covers yin volume (up to 8000), point capacity, the pour limit and fill speed, and recovery; the price of actions and the damage of techniques do not grow. Curve points are in the server config (`chakraCurve`).
- Yang (bodily) energy now trains on its own: running, landing blows and taking damage (server config `yangRun`, `yangHit`, `yangHurt`), up to 1000. Yin no longer pulls it along. `/chakrajutsu level <players> yang <rank>`.
- Stance points look like black squares where chakra grows from the centre (size is the amount); a point that spends chakra shrinks with a pulse on its edge and pixels flying out.
- G disperses all 12 stance points (before it skipped the eight new ones), the weapon charge and the overload.
- Walls, ceiling and water are held only by a charged Snake, which also pays for them; Tiger and Horse no longer do it. Running, jumps, dashes and tempo of Tiger and Horse are unchanged.
- Ram keeps the doubled recovery and now works as a collector: chakra poured into its point slowly comes back to the reserve twice over (yin and yang in half, never above the maximum; `ramReturnSeconds`, 30 s per full charge). A wound of the point or G loses what has not come back. Lines on the schematic run back from Ram to the orb while it pumps.
- Points at rest only leak slightly, less with control and not at all for a God of Shinobi (`idleLeak`). Ox, Dog's shield and Snake's dodge no longer pay to wait: Ox's hearts cost its charge only when a blow knocks them off.
- A seal's level (mastery) also grows from using its point: Tiger from dashes, Snake from walls and water, Dog from blows the shield took, Ox from hearts lost, Ram from the return, and so on; a point spent in full is worth four foldings. The level does not change how much chakra a point holds, it only opens new effects: Dog's thorns now open at the Sannin level of the Dog seal, not by control.
- A kunai charged with a nature looks different for each one, in hand and in flight: wind clings to the blade and stands a little past the edge and the tip, pale blue and flickering; lightning crackles in torn sparks; fire trails back in tongues; water runs round the blade in a ribbon with drops; earth thickens the blade with ochre stone facets; plain chakra is an even blue glow. Stronger charge, more of it.
- Wind blade: keep holding RMB on Monkey after a wind kunai is full and a long translucent wind blade grows out of the point. Its length (up to 1 block at zero control and 3 for a God) is also the reach of your blows, and damage grows with it (+35% per block). While it holds it slowly eats the kunai charge; a throw, G, putting the kunai away or running out of charge dissolves it. The taijutsu duel distance is untouched. All numbers in the server config (`windBlade*`).
- Kunai mark: your own charged kunai now has a steady mark of its own, seen from any side and at any pace, no longer only past five blocks or while the eyes are being topped up. With chakra in the eyes it is seen much farther, up to 128 blocks with full eyes (client setting `kunaiMarkFar`, up to 256; past the server view distance the kunai itself is not known to the client).
- Bird keeps the eyes at rest: the eyes no longer fade within a minute, only the slight idle leak of points. Old points (legs, torso, hand, eyes) now hold as much as their stance places give instead of being cut back to the base size.
- Sliding works on water. Landing on water with Shift slides along the surface instead of rolling: two waves part behind you in a wedge and spray fans out from under your feet (others see it too).
- The Shift jump to the ghost crosshair works from Snake and is paid by Snake. The aimed Ctrl dash (Tiger) and the Shift jump reach as far as each other with a full Bird; without Bird only 40% of it (`aimShort`). The jump costs half of a dash over the same distance (`jumpAimShare`), but not less than its height. The ghost crosshair still needs Bird.
- Falls are softened by the stance instead of the legs. A charged Snake alone takes about half of the fall, paying Snake chakra for every block above the safe height. Snake with Ox takes nearly all of it, even from great heights, but costs more, and the landing is heavy: dust ring and a shock wave. Snake with Dog is cheap, and the rest of the blow hits the Dog shield. Ox or Dog without Snake, Tiger and Horse no longer soften falls; the Shift roll is free as before. Numbers in the server config (`fall*`).
- Walls and ceilings: you leave them only with Space. At an edge with no face to step onto you stop, as when crouching at a block edge, instead of falling; you fall only when Snake runs out of chakra or leaves the stance. The control-based slip is gone with the new points. Running up a wall over a one-block ledge into the next wall no longer ends the run: while you keep moving you go straight onto the next wall, sprinting too. Climbing a wall up into a ceiling keeps your view in the world: you look at the ceiling you climbed onto.
- `/dev max` now raises yang chakra to its limit and fills it, and opens every nature; `/dev reset` also resets yang, seal levels, point charges and point natures.
- A wake on the water of our own: whoever runs or slides on water on chakra leaves two waves parting in a wedge on the surface, slowly fading, with a ring of foam at the feet; stronger with speed and in a slide. Every player sees it. It can be turned off on the Screen tab and turns itself off when the Wakes mod is installed.
- Nature in body points: a point takes the nature chosen on Alt when chakra is poured into it (R). Fire in the hand (Monkey) sets the target alight; fire in the Dog shield sets an attacker close by alight; water in the legs swims faster; wind in the legs jumps higher; lightning in the legs moves faster; wind in the throat (Dragon) keeps your air under water. While working, the point spends a little chakra (`natureUpkeep`). Other combinations do nothing yet.
- Chakra shrouds sit where the point is charged and are drawn as a contour, like an aura seen by sensing: the colour is always chakra blue, the nature shows in the shape. Fire — tongues rising, lightning — jagged sparks running along the outline, wind — thin sharp streams, water — smooth waves, earth — rough angular plates. Ox now gives the whole-body shroud the Dog shield used to have.
- A slide on water ends in a wall of water rising around you: the faster you slid in, the higher it is (about 1.5 to 5 blocks) and the longer it stands (1 to 4 seconds). Nobody sees you or your name through it, mobs outside lose you, sensing still feels your aura. You can walk through it and throw a kunai out of it. Numbers are in the server config.
- Yang chakra now grows on the same curve as yin: a God of Shinobi has 8000 of both, and yang recovers in the same proportion. With equal training and a half-and-half mix both halves run out together (before, yang topped out at 1000 against 8000 of yin and ran dry eight times sooner).
- Snake + Ox landing from a height makes a real shockwave: everyone around is thrown back (closer ones harder), the radius and push grow with the height and the Ox charge; whoever is right under your feet takes a hit like a falling anvil (a helmet helps) and is stunned for a moment. No blocks break, players only with PvP on. A see-through ring flies out through the air to the edge of the wave, dust runs along the ground, the camera of those close by shakes (if that option is on).
- Walls: branches and leaves next to a trunk no longer take you off the wall while you climb up or sideways; you step down onto the ground only when going down.
- On a wall your own chakra sparks at the feet no longer hang in a cloud in the middle of the screen; after a Snake landing you see only a few sparks (others see the full cloud).
- Camera on walls: on every change of surface (floor, wall, ceiling, outer and inner corners) your view in the world stays where it was; before, sometimes it did not move and sometimes it turned the old way.
- A charged kunai now glows on the model itself, like the eyes do: wind clings to the blade and stands a little past the edge, the wind blade grows from the tip as a long see-through blade; lightning jumps around the blade in torn bolts; fire licks back from the edges; water runs round the blade in a ribbon; earth thickens it with stone facets; plain chakra is an even blue glow. It stays on the blade in a swing, a run and a camera turn, in first and third person, for other players too, and on a kunai in flight. Ordinary particles are only a small addition now (sparks, a flame, drops).
- Chakra shrouds redone: the shroud is now a living shell outside the skin and armour; its surface flows and ripples all the time, the top stretches up and trails back when you dash. Its thickness follows how much chakra is in the point: a thin layer when there is little, clearly bigger when full. The Ox shroud is the same shell over the whole body. The colour is the chakra colour for every nature; a nature only adds its shape on top (fire tongues, lightning bolts, thin wind streams, water rings, stone plates).

- Your own body is visible in first person: look down and you see your torso and feet, on walls and ceilings they stand on the surface, so you can tell where your feet are. It is the same model others see (our animations, armour, shrouds), without the head and helmet; arms and held items stay the usual first-person ones so nothing doubles. The body sits a little behind the camera so the camera is never inside it; it is not drawn while lying, sliding, rolling, swimming or gliding. Off in the menu (Screen, Your body in first person); it steps aside by itself when First-person Model or Real Camera is installed.

- After the first in-game check: the first-person body shows both arms, never your own eyes or head layers, does not jump into the camera when you look straight down (it is set back along the body's direction, smoothly), and is not drawn in meditation.
- Ceiling: the camera still flips over on a change of surface, but your view turns together with the body, so you keep going where you were going (up a wall, then on along the ceiling away from it), never back.
- Kunai: held by the handle with the point forward, in first and third person; while it carries a nature the plain blue chakra glow and the blue sparks at the hand are gone.
- The Horse is its own point now (by the heart): dashes (Ctrl, R in the air, to an enemy, behind, to a kunai, shunshin) spend only the Tiger; speeding up into a run spends only the Horse; tempo itself (running and bounces in tempo) costs no chakra at all. While the Horse point is charged, body (yang) chakra recovers faster (less while sprinting), at a small cost of the Horse charge. The seal is one constant; the numbers are in the server config.
- Meditation restores yang exactly as fast as yin (the same share of the reserve per tick, whatever your hunger): before, yang only got ×3 from being fed while yin with the concentration seal got its own big multiplier. Fainting recovery restores yang by its volume.
- The portion slider at the very top (from the Sannin control mark) spends the whole point at once on a move, with a burst of chakra pixels around you.
- Mod particles are our own pixels now (puffs, block crumbs, drops, sparks, flames, chakra, hits, flashes): square, sharp, no blurred vanilla sprites, in movement, taijutsu, kunai, natures, water, falls and the shockwave. Techniques keep their look for now.
- The water wall is made of water blocks: a ring of columns a block wide, the animated water of the world in the biome's colour, rising in 1/8-block steps, solid enough to hide behind. The wake on the water is drawn in square pixels too.
- Lightning shroud, new look (like the Raikage's): a wide flat aura made of lightning teeth behind the body, always facing the camera, see-through with a brighter edge, on the pixel grid; the teeth jump in length and creep upward. Over it 1–3 long arcs with a white core and a blue edge wind around the body and change shape in jumps. More chakra — brighter, more and longer arcs; the aura grows only a little. Water, wind, earth and plain chakra got the same flat aura with their own outline and second layer: water — a rounded outline with waves running up and two swirling jets; wind — long sharp sickles and thin crescents across the body; earth — big angular facets with ribs and rising shards; plain — a calm egg-shaped outline that breathes, with slow motes. Fire got the same aura with its own outline: narrow at the feet, wider at the shoulders, ragged tongues of different heights on top, with embers.
- Chakra in the palm has no particles any more: the hand itself glows in pixels, like the eyes — a light blue tint on the hand, a glow around it fading in three steps (the outer one flickers) and a couple of light pixels rising; in first and third person and on other players.
- Snake + Ox landing shockwave now really goes off: before, a chakra hop cut the fall down to the height you jumped from, so the wave almost never fired; now it counts the whole drop from the top of the jump, also in creative. The wave hurts everyone around (more at the centre; config quakeDamage), throws them off, and whoever is right under your feet takes an anvil hit. The ring is drawn in pixels: a bright crest along the ground with a stepped glow, a wall of cells rising over it and a second ring through the air at chest height; it lives longer. No more block-coloured crumbs.
- The Horse alone gives chakra hops again, speeding up gradually to the tempo: half of its charge flows into the legs. Dashes still need the Tiger.
- Overload is counted in time: a novice can hold R past a full stance for 1.5 s with no harm and 3 s more of growing warnings (denser sparks, faster and higher sound, crackle, wounds from a third) before the blast — 4.5 s in all; at full control 5 + 10 = 15 s. All in the server config.
- Kunai stance grip is back as it was; the kunai is held by the handle, blade forward, only outside the stance (just in the hand).
- First-person body: it was never drawn for anyone who had ever meditated (the check read meditation experience instead of "meditating now"). Fixed; it hides only while you meditate.
- Running on chakra no longer drops block-coloured crumbs at your feet.
- Fixed a game freeze: a kunai thrown with a huge charge (God of Shinobi, slider at max) flew hundreds and thousands of blocks per tick, and the world froze when it struck. A kunai now flies at most 8 blocks per tick; the damage above that is kept and hits on impact.
- Dōjutsu (looks only, for testing, in 0.9 they stay a placeholder): besides the three-tomoe Sharingan there are now Sharingan with one and two tomoe, Mangekyō, Byakugan, Rinnegan, Rinne Sharingan, Tenseigan, Sage Mode and Tailed Beast Mode, all in the same "pixel light" style: each glows its own colour, has its own drawing up close and its own simple shape from 15 blocks; the Sharingan glows brighter with each tomoe, so its stage can be guessed from afar. On switching on and on a technique each kind shows its own flourish (circling tomoe, spinning blades, spreading squares, rays, gathering nature energy, flames); the Byakugan's veins are always visible. Operator command: `/chakrajutsu eyes <sharingan|sharingan1|sharingan2|mangekyo|byakugan|rinnegan|rinnesharingan|tenseigan|sage|bijuu> on|off [players]` (Russian names work too). They give nothing in a fight yet.

**RU**
- Колесо стихий на левом Alt: держишь Alt (без клавиши чакры) — открывается колесо, ведёшь мышь на стихию и отпускаешь. Выбираешь до того, как вливать чакру. Пять стихий по кругу (огонь, ветер, молния, земля, вода — каждая сильнее следующей), в центре обычная чакра. Стихии, которых у тебя нет, тусклые и не выбираются; выбранная обведена зелёным. При первом входе каждому выпадает одна случайная стихия. Пока выбор ни на что не влияет. Alt вместе с клавишей чакры, как и раньше, — чакра в глаза. Команда оператора: `/chakrajutsu element <игроки> <fire|wind|lightning|earth|water> on|off`.
- Боевая стойка, первая часть. В открытом колесе печатей короткая ЛКМ — печать Конфронтации: колесо остаётся открытым и переходит в режим стойки (уже сложенные печати сбрасываются), дальше складываешь печати стойки и отпускаешь клавишу колеса. Ещё одна короткая ЛКМ — обратно к технике. Мест в стойке по контролю: Академия 2, Генин 3, Чунин 4, Джонин 6, Санин 8, Бог шиноби 12; повтор печати занимает ещё место, и её точка будет заряжаться вдвое сильнее. Места видны кружками в центре колеса; пустая сборка оставляет прежнюю стойку; по умолчанию стойка — один Тигр; она переживает смерть и выход. Двенадцать точек тела пока только данные: наполнение стойки и что даёт каждая печать — дальше. Долгая ЛКМ, как и раньше, — печать чакры в руке.
- Печати, которыми владеешь на уровне Бога шиноби, складываются без рук: позы печати не видно ни тебе, ни другим.
- Геном — врождённые склонности персонажа. При первом входе открывается экран: отмечаешь до трёх предпочтительных из восьми, жмёшь «Готово», и выпадают четыре (у отмеченных шанс втрое выше, но не наверняка); остальные выключены. Сколько выпадает — настройка мира `genomeCount` (1–8, в serverconfig). Активный геном ускоряет вдвое рост своего навыка и вдвое замедляет рост слабой стороны; старт и предел у всех одинаковые. Объём: объём чакры / контроль. Оружие: кендзюцу, сюрикен, букидзюцу, марионетки / ниндзюцу. Интеллект: всё обучение ×1,5 / ловкость чакры. Медицина: ирё / гендзюцу. Запретное: дзюиндзюцу / всё остальное ×0,75. Печати: фуиндзюцу и призыв / телесная сила. Кеккей генкай и Вторая стихия пока заглушки: бонуса нет, штрафа к здоровью нет; слабая сторона второй стихии (сендзюцу) работает. Геном виден на вкладке «Геном» в меню мода (временно). Команда оператора: `/chakrajutsu genome <игроки>`, `... <геном> on|off`, `... reset` (снова экран выбора), `... kekkei <имя|none>`.
- Стойка в деле. Если стойка не по умолчанию (не один Тигр), R наполняет её: поток делится между печатями, повтор берёт большую долю, полная или раненая насквозь точка отдаёт свою долю остальным. Тигр наполняется со скоростью ног, остальные — как туловище; в воздухе — только Тигр, Лошадь и Змея. Тигр, Собака, Обезьяна и Птица держат чакру в ногах, туловище, ладони и глазах, как раньше; у остальных восьми свои точки, повтор даёт точке +50% вместимости. Без доливки точка утекает, как глаза, а убранная из стойки пустеет за две секунды.
- Что даёт заряженная точка (при полном заряде; меньше заряда — слабее, рана её зоны ослабляет, пока вливаешь чакру в технику — 40%): Крыса прячет твою чакру от чужого чутья до 70%. Бык даёт до четырёх золотых сердец из своего заряда (не поверх золотого яблока) и снимает отбрасывание. Заяц удваивает радиус чутья. Дракон прибавляет до 0,15 действующего контроля (не ранг и не места). Змея первой платит за воду и стены и за 20 с выше половины копит одно уклонение: следующий удар мимо. Лошадь первой платит за бег и вдвое меньше утомляет. Баран вдвое ускоряет восстановление синей чакры. Обезьяна бросает кунай до 25% быстрее. Тигр прибавляет ударам вблизи до 20% за немного чакры ног, Кабан — до 30% и ещё до 20% на скорости, отбрасывает сильнее. Шипы Собаки с контроля Санина: 30% того, что принял щит, уходит ударившему ближе пяти блоков.
- Выбранная стихия работает в заряженном оружии и заряженном ударе рукой: огонь поджигает, вода тушит и замедляет, земля сильнее отбрасывает и ломает поднятый щит, молния пробивает броню и коротко сводит ноги, ветер режет на 15% сильнее, а заряженный бросок летит на 15% быстрее. Техники и их стихии не тронуты.
- Геномы-заглушки (кеккей генкай, вторая стихия) больше не выпадают и не отмечаются: четыре выпадают из шести рабочих. Настройка мира `genomeStubs` возвращает их.
- Отдельной зарядки глаз (Alt + клавиша чакры), туловища (Shift + R) и руки (зажатая ЛКМ в колесе печатей) больше нет: это делают Птица, Собака и Обезьяна в стойке, а R наполняет стойку. Ноги остались за Тигром, поэтому стойка по умолчанию (один Тигр) заряжает ноги на R, и движение такое же, как раньше. Обезьяна с оружием в руке заряжает оружие и держит заряд куная, пока он в руке. Настройка мира `legacyChargeKeys` (выключена) возвращает старые клавиши.
- Серый человечек у шара чакры заменён 12 точками стойки на силуэте: яркость — заряд, краснота — рана; точки вне стойки едва видны; Бык (позвоночник, открыт только сзади) — кольцо вокруг Барана; светлая черта под стопами — уклонение Змеи готово. Прежний человечек включается на вкладке «Экран».
- Раны 12 точек. Удар ранит точку, в которую попал, целиком; рядом, в той же зоне, — ближайшую точку на 40%; удар по телу сзади ранит Быка. Раненая точка медленнее наполняется, и её печать слабее на ту же долю; раненая насквозь выключена, пока не заживёт. Прежние последствия перешли на точки: Обезьяна — печати и заряд руки медленнее, Тигр — бег медленнее и прыжок ниже, Собака — телу больше урона. Удар приходит немного не туда, куда метили (0,18 блока у новичка, 0,02 у Санина тайдзюцу), но не за пределы зоны; метка защиты стоит там, куда он придёт. Уклонение Змеи спасает и от удара тайдзюцу.
- `/dev` показывает стойку, места, уклонение Змеи, стихию, геном и у каждой печати заряд, вместимость, силу и рану точки.
- Поза рук Конфронтации: в режиме стойки колеса печатей, до первой печати, обе руки стоят перед грудью, пальцы вверх.
- Пропуск печатей: печать техники можно не складывать, если она проведена в стойке (заряжена хотя бы на пятую часть). Две последние складываются всегда, техники из одной-двух печатей не сокращаются, полная цепочка подходит всегда. Сколько можно пропустить — по контролю: в Академии ни одной, Генин 1, Чунин 2, Джонин 3, Санин 4, Бог — все. Если короткий ввод подходит нескольким известным техникам, выходит та, что применял чаще. В колесе у проведённой печати тусклое синее кольцо; подсказка обучения принимает и печать после пропускаемой. В среде разработки при запуске проверяется, что ни один ввод не подходит двум техникам (сейчас таких нет).
- Пружина: пока чакра идёт в технику, стойка работает на 40%, потом за секунду возвращается. На бег, рывки, воду и стены не действует.
- Печать уровня Бога шиноби одной рукой складывается без замедления.
- ПКМ в колесе печатей, когда курсор на Обезьяне и в руке оружие: колесо закрывается без печатей, пока держишь ПКМ — чакра течёт в оружие, заряженный кунай бросается по ЛКМ. Заряженный кунай больше не гаснет за полсекунды, а держит чакру, как другое оружие, и проходит сквозь половину брони цели.
- Двойное S в бою тайдзюцу: второе нажатие сразу после подсечки — шуншин назад, он отменяет подсечку (если ей не больше полсекунды). Метки пропадают у обоих, откат возвращается, и бой 2 секунды не рвётся, пока возвращаешься.
- Две ауры: чувствуешь другого, если расстояние меньше твоего чутья плюс его ауры чакры. Чутьё — 16 блоков, Заяц в стойке раздвигает его до 64 (наполовину сам, остальное с искусством сенсорики). Аура — 8–48 блоков по силе чакры и по 2 за каждую проведённую точку стойки; Крыса её прячет. Птица (чакра в глазах) читает только то, куда смотришь: заряжены голова, тело, руки или ноги; при слабой сенсорике (ниже Генина) — только «заряжен». Другим уходят лишь эти четыре зоны и размер ауры, список печатей — никогда.
- Геномы зеркальные: у каждого из 8 есть пара, где сильная и слабая стороны наоборот (контроль + / объём −, здоровье + / кеккей генкай −, природная энергия + / вторая стихия −, ниндзюцу + / оружие −, ловкость чакры + / всё обучение −, гендзюцу + / медицина −, всё обучение, кроме запретного, + / запретное −, телесная сила + / печати −). Обе стороны одной пары не выпадают вместе и не отмечаются вместе; выпадает по-прежнему 4, теперь из 6 открытых пар (пары кеккей генкай и второй стихии — заглушки). На экране генома пары стоят рядом.
- Тигр и Лошадь (движение). Прыжки на чакре — с любой из двух. Один Тигр: прыжки и рывки сразу на наибольшей скорости, на 30% дороже, без темпа; он даёт рывки к врагу, за спину, на блок и к кунаю и рывки R в воздухе. Одна Лошадь: темп — разгон от прыжка к прыжку до скорости темпа и дальше на нём, окна отскока, инерция при приземлении, — но без тех рывков. Обе — всё. Ни одной — обычное движение. Лошадь теперь льёт в ноги, как Тигр (один запас ног; с обоими его наполняет Тигр). У стойки по умолчанию (один Тигр) темпа теперь нет.
- Обезьяна и зацеп на Shift: висеть на стене и потолке могут все, но без заряженной Обезьяны через полсекунды соскальзываешь; с ней висишь, пока есть её заряд (полного хватает примерно на два прежних зацепа).
- Без заряженной Птицы в стойке нет призрачного прицела.
- Предпочтения генома как в концепте: первый отмеченный — главный (в кольце, вдвое чаще), ещё до двух — в полтора раза чаще.
- Подсказки колеса печатей: ЛКМ — «стойка (Конфронтация)»; ПКМ на Обезьяне с оружием в руке — «чакра в оружие».
- `/chakrajutsu element` понимает `all` и русские имена (огонь, ветер, молния, земля, вода).
- Колесо стихий — цветные шестиугольники с иероглифом: 気 обычная чакра, 火 огонь, 風 ветер, 雷 молния, 土 земля, 水 вода.
- Колесо стихий на Alt — флик-меню: зажал Alt, дёрнул мышью к стихии, отпустил. Отпустил без флика — обычная чакра (центр); флик к закрытой стихии или уход из окна по Alt+Tab выбор не меняют. Янтарным обведено то, что выберется при отпускании, центр тоже.
- Любая техника со стихией требует выбрать эту стихию на Alt до впуска чакры (конфиг сервера `elementMustMatch`).
- R наполняет только ладонь Обезьяны, даже с оружием в руке. Оружие заряжается только ПКМ на Обезьяне в колесе печатей и всегда берёт стихию, выбранную на Alt. Без Обезьяны в стойке колесо об этом скажет.
- Места стойки делятся между сложенными печатями по весу, без остатка: один Тигр при трёх местах занимает все три; Тигр, Тигр, Лошадь — две трети и треть. Большая доля вмещает больше и сильнее.
- R + колесо мыши решает, сколько из того, что лежит в точках, влить прямо сейчас: на максимуме уходит всё разом (было полточки — потратилась половина), потом наполняешь снова. Сколько можно влить за раз, зависит от контроля и ян-энергии.
- Инь и ян: синяя чакра теперь «Инь-чакра (духовная)», красная энергия — «Ян-чакра (телесная)», в медитации они рядом. Чакра для стойки и техник — смесь обеих, пока пополам (доля хранится у каждой техники, чтобы потом настроить); кончилась одна половина — новой чакры не собрать. 15% ян так не берётся, чтобы смешивание не роняло в обморок.
- У шара чакры фон инь-ян (синяя на белой половине, красная на чёрной); при наполнении видно, как цвета сливаются.
- От шара к каждой точке стойки, пока она наполняется, бегут тонкие линии чакры (переключатель на вкладке «Экран»).
- В медитации временная справка: что даёт каждая из 12 печатей в стойке (переключатель на вкладке «Экран»; на время альфы и беты).
- Полные точки ничего не берут: поток идёт только в незаполненные. Если все полны, а R держишь дальше, — перегруз: контроль даёт запас прочности, потом дрожит схема, искры и звук предупреждают, точки получают раны, а в самом конце — взрыв (смертельно или почти, и задевает тех, кто рядом; блоки целы, если не включён `overloadBreaksBlocks`). Отпустил R — плавно спадает. Все числа — в конфиге сервера.
- Рост к Богу шиноби: новичок как был; пределы чакры растут по кривой (Генин ×1,1, Чунин ×1,25, Джонин ×1,5, Санин ×2, Бог ×10), почти весь прирост — между Санином и Богом. Это объём инь (до 8000), вместимость точек, предел и скорость вливания, восстановление; цена действий и урон техник не растут. Точки кривой — в конфиге сервера (`chakraCurve`).
- Ян (телесная) качается отдельно: бег, удары и полученный урон (конфиг `yangRun`, `yangHit`, `yangHurt`), до 1000. За инь она больше не тянется. `/chakrajutsu level <игроки> yang <ранг>`.
- Точки стойки — чёрные квадраты, в которых чакра растёт от центра (размер — количество); точка, которая тратит чакру, сжимается, кромка пульсирует, наружу отлетают пиксели.
- G рассеивает все 12 точек стойки (раньше восемь новых не трогала), заряд оружия и перегруз.
- По стенам, потолку и воде держит только заряженная Змея, она и платит; Тигр и Лошадь этого больше не дают. Бег, прыжки, рывки и темп Тигра и Лошади не изменились.
- Баран сохраняет двойное восстановление и теперь работает как сборщик: чакра, влитая в его точку, постепенно возвращается в запас вдвое (инь и ян пополам, не выше максимума; `ramReturnSeconds`, 30 с на полный заряд). Рана точки или G — невозвращённое пропадает. Пока Баран качает, линии на схеме бегут от него обратно к шару.
- Точки в покое только слабо утекают, меньше с контролем, у Бога шиноби — совсем нет (`idleLeak`). Бык, щит Собаки и уклонение Змеи больше не платят за ожидание: сердца Быка стоят заряда, только когда удар их сбил.
- Уровень печати (владение) растёт и от работы её точки: Тигр — от рывков, Змея — от стен и воды, Собака — от принятых щитом ударов, Бык — от сбитых сердец, Баран — от возврата и т. д.; точка, потраченная целиком, стоит четырёх складываний. Уровень не меняет, сколько чакры держит точка, он только открывает новые эффекты: шипы Собаки теперь с уровня Санина у печати Собаки, а не по контролю.
- Кунай со стихией у каждой стихии выглядит по-своему, в руке и в полёте: ветер облегает клинок и чуть выходит за кромку и остриё, бледно-голубой, мерцает; молния трещит рваными искрами; огонь тянется языками назад; вода бежит лентой вокруг клинка с каплями; земля утолщает клинок охристыми каменными гранями; обычная чакра — ровное голубое свечение. Сильнее заряд — больше свечения.
- Клинок ветра: когда кунай с ветром полон, держи ПКМ на Обезьяне дальше — из острия плавно вырастает длинный полупрозрачный клинок ветра. Его длина (до 1 блока при нулевом контроле и до 3 у Бога) — это и дальность удара, урон растёт вместе с ней (+35% за блок). Пока держится, понемногу ест заряд куная; бросок, G, убранный кунай или конец заряда его рассеивают. Дистанция дуэли тайдзюцу не меняется. Все числа — в конфиге сервера (`windBlade*`).
- Метка куная: у своего заряженного куная теперь ровная собственная метка, видна с любой стороны и на любом ходу, а не только дальше пяти блоков и пока доливаешь глаза. С чакрой в глазах видна намного дальше, до 128 блоков при полных глазах (настройка клиента `kunaiMarkFar`, до 256; дальше дальности прорисовки сервера клиент о кунае не знает).
- Птица держит глаза в покое: они больше не гаснут за минуту, только слабая утечка точек. Старые точки (ноги, туловище, ладонь, глаза) держат столько, сколько дают места стойки, а не обрезаются до базовой вместимости.
- Подкат работает на воде. Приземление на воду с Shift — вместо кувырка слайд по поверхности: за спиной клином расходятся две волны, из-под ног веером летят брызги (видят и другие).
- Прыжок Shift к призрачному прицелу — от Змеи, платит Змея. Прицельный рывок Ctrl (Тигр) и прыжок Shift при полной Птице достают одинаково далеко, без Птицы — на 40% (`aimShort`). Прыжок стоит половину рывка на ту же длину (`jumpAimShare`), но не меньше цены высоты. Призрачный прицел по-прежнему нужен Птице.
- Падение гасит стойка, а не ноги. Заряженная Змея одна гасит около половины удара, тратя свою чакру за каждый блок сверх безопасной высоты. Змея с Быком гасят почти всё даже с большой высоты, но дороже, и приземление тяжёлое: пыль кольцом и ударная волна. Змея с Собакой — дёшево, а остаток удара принимает щит Собаки. Бык или Собака без Змеи, Тигр и Лошадь падение больше не гасят; перекат на Shift бесплатный, как был. Числа — в конфиге сервера (`fall*`).
- Стены и потолок: уходишь с них только по пробелу. У края, за которым встать некуда, останавливаешься, как при приседании на краю блока, а не падаешь; падаешь, только когда у Змеи кончилась чакра или её нет в стойке. Соскальзывание по контролю с новыми точками убрано. Бег вверх по стене через уступ в один блок на следующую стену больше не обрывается: пока жмёшь движение, сразу встаёшь на следующую стену, и на бегу тоже. Долез по стене до потолка — взгляд в мире прежний: смотришь на потолок, на который залез.
- `/dev max` теперь поднимает ян-чакру до предела и заполняет её, открывает все стихии; `/dev reset` сбрасывает и ян, уровни печатей, заряды и стихии точек.
- Свой след на воде: кто бежит или скользит по воде на чакре, за тем по поверхности клином расходятся две волны и плавно гаснут, у ног — пенное кольцо; сильнее с быстротой и в слайде. Видят все игроки. Выключается на вкладке «Экран», а при установленном моде Wakes выключен сам.
- Стихия в точках тела: точка берёт стихию, выбранную на Alt, когда в неё льют чакру (R). Огонь в руке (Обезьяна) поджигает цель; огонь в щите Собаки поджигает ударившего вблизи; вода в ногах — быстрее плаваешь; ветер в ногах — прыжки выше; молния в ногах — быстрее двигаешься; ветер в горле (Дракон) — не кончается воздух под водой. Пока эффект работает, точка понемногу тратит чакру (`natureUpkeep`). Остальные сочетания пока ничего не дают.
- Покровы чакры — на том месте, где заряжена точка, и рисуются контуром, как аура в сенсорике: цвет всегда цвет чакры, стихию видно по форме. Огонь — языки вверх, молния — рваные разряды по контуру, ветер — тонкие острые потоки, вода — плавные волны, земля — грубые угловатые пластины. Покров по всему телу, который раньше давал щит Собаки, теперь даёт Бык.
- Слайд по воде кончается стеной воды вокруг тебя: чем быстрее влетел, тем она выше (примерно 1,5–5 блоков) и дольше стоит (1–4 секунды). Сквозь неё не видно ни тебя, ни ника, мобы снаружи теряют цель, сенсорика ауру всё равно чует. Пройти сквозь неё и бросить из-за неё кунай можно. Числа — в настройках сервера.
- Ян-чакра растёт по той же кривой, что инь: у Бога шиноби 8000 того и другого, восстанавливается ян в той же пропорции. При равной прокачке и смеси пополам обе половины кончаются вместе (раньше ян упирался в 1000 против 8000 инь и кончался в восемь раз быстрее).
- Приземление со Змеёй и Быком с высоты даёт настоящую ударную волну: всех вокруг отбрасывает (ближних сильнее), радиус и сила растут с высотой и зарядом Быка; тот, кто прямо под ногами, получает как от падающей наковальни (шлем помогает) и на миг оглушён. Блоки не ломает, игроков — только при включённом PvP. По воздуху до края волны разлетается прозрачное кольцо, по земле бежит пыль, у стоящих рядом дрожит камера (если эта опция включена).
- Стены: ветки и листва сбоку от ствола больше не снимают со стены, пока лезешь вверх или вбок; на землю встаёшь только спускаясь.
- На стене свои искры чакры у ступней больше не висят облаком посреди экрана; после приземления со Змеёй себе — несколько искр (другие видят всё облако).
- Камера на стенах: на любом переходе (пол, стена, потолок, внешний и внутренний угол) взгляд в мире остаётся прежним; раньше она то не двигалась, то поворачивалась по-старому.
- Заряженный кунай светится на самой модели, как глаза: ветер облегает клинок и чуть выходит за кромку, клинок ветра растёт от острия длинным прозрачным лезвием; молния скачет вокруг клинка рваными разрядами; огонь лижет назад от кромок; вода бежит лентой вокруг клинка; земля утолщает его каменными гранями; обычная чакра — ровное голубое свечение. Держится на лезвии во взмахе, на бегу и при повороте камеры, от первого и третьего лица, у других игроков и на летящем кунае. Обычные частицы — теперь только мелкая добавка (искры, огонёк, капли).
- Покровы переделаны: покров — живая оболочка снаружи скина и брони, её поверхность всё время течёт и колышется, верх тянется вверх и стелется назад в рывке. Толщина — от того, сколько чакры в точке: мало — тонкий слой, полная — заметно больше. Покров Быка — та же оболочка по всему телу. Цвет у всех стихий один — цвет чакры; стихия добавляет поверх только свою форму (языки огня, разряды молнии, тонкие потоки ветра, кольца воды, каменные пластины).

- Своё тело от первого лица: опустил взгляд — видишь туловище и ноги, на стене и потолке они стоят на поверхности, по ним видно, где твои ступни. Это та же модель, что видят другие (наши анимации, броня, покровы), без головы и шлема; руки и предметы в них — обычные от первого лица, ничего не двоится. Тело чуть позади камеры, чтобы камера не оказывалась внутри; лёжа, в слайде, кувырке, плавании и полёте не рисуется. Выключается в меню («Экран» → «Своё тело от первого лица»); если стоит First-person Model или Real Camera, уступает им само.

- После первой проверки в игре: у своего тела от первого лица видны обе руки, свои глаза и слои головы не рисуются, при взгляде ровно вниз тело не прыгает в камеру (сдвиг назад идёт по направлению тела, плавно), в медитации тело не рисуется.
- Потолок: камера на переходе по-прежнему переворачивается, но взгляд поворачивается вместе с телом — идёшь туда же, куда шёл (вверх по стене, дальше по потолку от неё), а не назад.
- Кунай: хват за рукоять, остриё вперёд, от первого и третьего лица; когда в нём стихия, обычного голубого свечения и голубых искр у руки больше нет.
- Лошадь — своя точка (у сердца): рывки (Ctrl, R в воздухе, к врагу, за спину, к кунаю, шуншин) тратят только Тигра, разгон до бега — только Лошадь, сам темп (бег и отскоки в темпе) чакру не тратит вовсе. Пока точка Лошади заряжена, телесная (ян) чакра восстанавливается быстрее (на бегу слабее) и понемногу тратит заряд Лошади. Печать — одна константа, числа — в настройках сервера.
- Медитация восполняет ян ровно так же быстро, как инь (та же доля запаса за тик, при любой сытости): раньше ян получал только ×3 от сытости, а инь с печатью концентрации — свой большой множитель. Восстановление после обморока — по объёму ян.
- Ползунок порции до упора (с метки Санина в контроле) — движение тратит всю чакру точки разом, вокруг вспыхивают пиксели чакры.
- Частицы мода — свои пиксели (облачка, крошки блоков, капли, искры, огоньки, чакра, удары, вспышки): квадратные, чёткие, без размытых ванильных спрайтов — в движении, тайдзюцу, кунаях, стихиях, на воде, при падении и в ударной волне. Техники пока выглядят как были.
- Стена воды — из блоков воды: кольцо столбов шириной в блок, анимированная вода мира в цвете биома, растёт ступенями по 1/8 блока, за ней правда не видно. След на воде — тоже квадратными пикселями.
- Покров молнии — новый вид (как у Эя): широкая плоская аура из зубьев молнии позади тела, всегда лицом к камере, полупрозрачная, кромка ярче, по сетке пикселей; зубья скачком меняют длину и ползут вверх. Поверх 1–3 длинные дуги с белым ядром и синей кромкой обвивают тело и скачком меняют форму. Больше чакры — ярче, дуг больше и они длиннее; аура растёт лишь чуть-чуть. Вода, ветер, земля и обычная чакра получили такую же плоскую ауру со своим силуэтом и вторым слоем: вода — округлый контур с бегущими вверх волнами и две струи-завитка; ветер — длинные острые серпы и тонкие полумесяцы поперёк тела; земля — крупные угловатые грани с рёбрами и поднимающиеся осколки; обычная — спокойный контур-яйцо, чуть дышит, редкие искорки. Огонь — та же аура со своим силуэтом: у ног узко, к плечам шире, сверху рваные языки разной высоты, вверх летят угольки.
- Чакра в ладони — без частиц: кисть светится сама пикселями, как глаза — лёгкий голубой отлив на кисти, вокруг ореол тремя ступенями (внешняя мерцает), вверх поднимается пара светлых пикселей; от 1-го и 3-го лица и у других игроков.
- Ударная волна Змеи и Быка теперь правда срабатывает: раньше отскок на чакре срезал падение до высоты, откуда прыгнул, и волна почти никогда не случалась; теперь считается вся высота с вершины прыжка, и в творческом режиме тоже. Волна бьёт всех вокруг (у центра сильнее, конфиг quakeDamage), раскидывает, а кто прямо под ногами — получает наковальней. Кольцо пиксельное: яркий гребень по земле с ореолом ступенями, над ним стенка из клеток и второе кольцо по воздуху на уровне груди; держится дольше. Цветных крошек блоков больше нет.
- Одна Лошадь снова даёт прыжки на чакре с постепенным разгоном до темпа: половина её заряда переливается в ноги. Рывкам по-прежнему нужен Тигр.
- Перегруз считается временем: новичок держит R сверх полной стойки 1,5 с без последствий и ещё 3 с нарастающих предупреждений (искры гуще, звук чаще и выше, треск, раны с трети) до взрыва — всего 4,5 с; при полном контроле 5 + 10 = 15 с. Всё в серверном конфиге.
- Хват куная в стойке — как был; за рукоять, остриём вперёд, кунай держится только вне стойки (просто в руке).
- Тело от 1-го лица не рисовалось ни у кого, кто хоть раз медитировал (проверка смотрела опыт медитации, а не «медитирую сейчас»). Исправлено; прячется только во время медитации.
- Бег на чакре больше не сыплет у ног цветные крошки блоков.
- Исправлено зависание игры: кунай с огромным зарядом (Бог шиноби, ползунок до упора) летел сотни и тысячи блоков за тик, и мир зависал, когда он втыкался. Теперь кунай летит не быстрее 8 блоков за тик; урон сверх этого сохраняется и бьёт при попадании.
- Додзюцу (пока только вид, на пробу): кроме шарингана с тремя томоэ теперь есть шаринган с одним и двумя томоэ, мангекьё, бьякуган, риннеган, риннешаринган, тенсейган, режим мудреца и режим хвостатого, все в том же стиле «Свет пикселями»: каждый светится своим цветом, вблизи у него свой рисунок, а с 15 блоков — своя простая фигура; шаринган светится тем ярче, чем больше томоэ, так что стадию видно издалека. При включении и при технике у каждого вида свой почерк (кружат томоэ, раскручиваются лопасти, расходятся квадраты, лучи, стекается природная чакра, пламя); вены бьякугана видны всегда. Команда оператора: `/chakrajutsu eyes <sharingan|sharingan1|sharingan2|mangekyo|byakugan|rinnegan|rinnesharingan|tenseigan|sage|bijuu> on|off [игроки]` (русские имена тоже работают: шаринган1, мангекьё, бьякуган, риннеган, риннешаринган, тенсейган, мудрец, хвостатый). В бою пока ничего не дают.

## 0.8.8-alpha

**EN**
- Landing roll: hold Shift in the last ~0.3 s before you touch the ground after a fast fall or a long jump. The fall damage is absorbed (about 12 blocks for a beginner, up to about 40 with full agility), your speed is kept and the character rolls forward over the head in the direction of travel (moving backwards or sideways, it rolls that way), seen the same in third person and by other players. Higher up, Shift still grabs walls as before: the roll only works right above the ground.
- Braking on the run with chakra is now S (back) instead of Shift.
- Stepping onto a ceiling from the floor or from hanging under a block keeps your view: you keep looking the same way, at the ceiling you were looking at, instead of the camera ending up turned around. Looking straight up no longer flips the direction either. Dropping back to the floor works the same way.
- Walking on a ceiling (leaves too) no longer drops you off its edge. Where the edge leads onto a side face with room for you, you go over onto it as before. Where it does not (a ragged tree crown, the ground close below), you stop at the edge and slide along it, like crouching at the edge of a block. You fall only on purpose: jump or run out of chakra in your legs. One-block holes are still stepped over.
- Landing roll only when you are moving. After a jump straight up, Shift before touching down is a soft crouch landing: the fall is absorbed the same way, but there is no roll.
- Walls and ceilings: holding Ctrl now shows the ghost crosshair there, as on the ground. It shows where a jump off the wall or ceiling will take you (the dash along your look, pushed away from the surface), an enemy or a stuck kunai you would dash to, and a ledge or block top you would land on. With Ctrl held, the jump goes onto that ledge. The dash up along the wall (Ctrl + W + jump, looking up) is unchanged.
- Fixed: a Ctrl jump off a wall or ceiling now flies to the ghost crosshair. Leaving the surface turned the view back to the floor before the target was picked, so the jump looked for a ledge or enemy in a different direction.
- Taijutsu: Body Flicker by keys works in the fight again. While the special moves (launch D, uppercut A, grab W, sweep S) are ready, a short tap of those keys is the move. While they are on cooldown, a double tap is Body Flicker as usual (legs at least half full). You cannot flicker while stunned.
- Slide: press Shift while sprinting to slide on your back, feet first. The body is 0.6 blocks high, so you pass under one-block gaps. Under a low ceiling the slide lasts longer; you stand up when you hit something or slow down.
- Bounce off an enemy: in the air next to an opponent, press jump to push off them like off a wall. You get one more jump (forward too if W is held); the opponent gets a light push down. Once per opponent per jump.
- Taijutsu has two new specials next to the launch (D) and the uppercut (A), on a short tap. W, grab: two marks at once, on both shoulders. Block neither and the opponent is thrown out of the fight, about five blocks over you towards where you look, and the fight ends; for two seconds you know where they flew: they are highlighted and can be hit with a dash strike (LMB) or dashed to (Ctrl + jump) without chakra in the eyes and even through someone else's mist. Block one and there is no throw, but the other lands as a plain strike; block both and nothing happens. S, leg sweep: a strong kick, a line across the shins from one side or the other. It is blocked only by drawing the defence line the opposite way, from its end to its start (a green arrow above it shows the way); missed, it knocks the opponent down, unable to strike or defend for 1.5 s. The cooldown is shared by all four; substitution cancels any of them. Keys can be changed in the mod menu (K → Keys).
- Magnet to the ground (stepping off an edge on the run pulls you down) works only when something to stand on is at most 5 blocks below. It never pulls you towards lava, fire, magma, a cactus or a berry bush.
- Dashes and jumps reach targets below you: a block via the ghost crosshair (a lower block on a diagonal too), a stuck kunai and enemies. A drop counts for about a third of its height in the reach, a rise counts in full. The ghost crosshair and the highlight show targets below as well.
- Timed obstacle course. Start, Checkpoint and Finish blocks (creative tab or `/give`), placed on your own builds; the arrow on the start points where you will run. A start creates a course, a finish and checkpoints join the nearest start (or the one remembered by the Course Key in your off hand).
  - Each block has a gate above it, a zone you have to cross: width 1–32 across the block's direction, height 1–16 above it, 3×3 by default. Gates turn with the block. Right-click a block in creative to set the size with sliders (and the name, on a start).
  - Gates are shown as see-through frames in creative or while holding the Course Key: the start is green, checkpoints are light blue, the finish is gold.
  - Stand in the start gate and the timer at the top of the screen waits at zero; leave it and it runs. Checkpoints can be taken in any order, all of them before the finish. Fell off? Backspace takes you back to the last checkpoint with the clock still running, or to the start with the clock reset.
  - Each player's best time is kept on the course. Right-click a start or finish, or use `/course top [name]`, for the record table. `/course list`, `/course leave`, and `/course rename <name>` for operators.
  - Jumps, dashes and rolls on a course train agility one and a half times faster, with a little extra for each checkpoint and for the finish.
  - A course is stored as its own structure (id, gates, checkpoints, records), so world generation can create one later, for example a small dungeon around it. No courses are generated yet.

**RU**
- Перекат при приземлении: зажми Shift в последние ~0,3 с перед касанием земли после быстрого падения или длинного прыжка. Урон от падения гасится (у новичка примерно до 12 блоков, с полной ловкостью до ~40), скорость остаётся, персонаж кувыркается через голову вперёд по ходу движения (движешься назад или боком — туда же); так же это видно от третьего лица и другим игрокам. Выше над землёй Shift по-прежнему цепляет за стену: перекат работает только у самой земли.
- Торможение на бегу с чакрой теперь на S (назад), а не на Shift.
- Переход с пола или из виса под блоком на потолок сохраняет взгляд: смотришь туда же, куда смотрел, и на тот же потолок, камера больше не оказывается развёрнутой. Взгляд отвесно вверх тоже больше не разворачивает направление. Обратно на пол — так же.
- По потолку (и по листве) больше не сходишь с края в пустоту. Если край ведёт на боковую грань и там есть место, переходишь на неё, как раньше. Если нет (рваный край кроны, земля близко внизу), упираешься в край и скользишь вдоль него, как в приседе на краю блока. Сорваться можно только намеренно: прыжком или когда в ногах кончилась чакра. Ямки в один блок по-прежнему перешагиваются.
- Кувырок при приземлении — только на ходу. После прыжка ровно вверх Shift перед касанием даёт мягкое приземление на корточки: падение гасится так же, но без кувырка.
- Стены и потолок: с зажатым Ctrl там теперь тоже виден призрачный прицел, как на земле. Он показывает, куда унесёт прыжок со стены или потолка (рывок по взгляду, от поверхности), противника или воткнутый кунай, к которым будет рывок, и уступ или верх блока, на который встанешь. С зажатым Ctrl прыжок и уносит на этот уступ. Рывок вверх вдоль стены (Ctrl + W + прыжок, глядя вверх) — как прежде.
- Исправлено: прыжок с Ctrl со стены или потолка летит к призрачному прицелу. Отрываясь от опоры, взгляд возвращался к полу раньше, чем выбиралась цель, и прыжок искал уступ или врага в другой стороне.
- Тайдзюцу: шуншин клавишами снова работает в бою. Пока особые приёмы (подброс D, апперкот A, захват W, подсечка S) готовы, короткое нажатие этих клавиш — приём. Пока они на откате, двойное нажатие — шуншин, как обычно (ноги полны хотя бы наполовину). Оглушённым мерцать нельзя.
- Подкат: на бегу (спринт) нажми Shift — проезжаешь на спине ногами вперёд. Тело высотой 0,6 блока, так что пролезаешь в щели высотой в блок. Под низким потолком скользишь дольше; упёрся или сбросил скорость — встаёшь.
- Отскок от врага: в воздухе рядом с противником нажми прыжок — оттолкнёшься от него, как от стены. Это ещё один прыжок (с W — и вперёд), а противника слегка толкает вниз. От одного и того же — раз за прыжок.
- В тайдзюцу два новых приёма рядом с подбросом (D) и апперкотом (A), коротким нажатием. W — захват: сразу две метки, на оба плеча. Не отбил ни одной — противник летит через тебя туда, куда смотришь, блоков на пять, за пределы боя, и бой кончается; две секунды ты знаешь, куда он улетел: он подсвечен, его можно ударить с налёта (ЛКМ) или рвануть к нему (Ctrl + прыжок) без чакры в глазах и даже в чужом тумане. Отбил одну — броска нет, но вторая доходит простым ударом; отбил обе — ничего. S — подсечка: сильный удар ногой, линия поперёк голеней с той или другой стороны. Отбить её можно только линией защиты навстречу, от её конца к началу (зелёная стрелка над ней показывает куда); пропустил — сбит с ног и полторы секунды не бьёт и не защищается. Откат у всех четырёх общий, подмена отменяет любой. Клавиши меняются в меню мода (K → Клавиши).
- Магнит к земле (сошёл с края на бегу — тянет вниз) работает, только если опора не дальше 5 блоков внизу. К лаве, огню, магме, кактусу и ягодному кусту не тянет никогда.
- Рывки и прыжки достают до целей внизу: блок по призрачному прицелу (и блок ниже на диагонали), воткнутый кунай и враги. Спуск идёт в дальность примерно третью своей высоты, подъём — целиком. Призрачный прицел и подсветка тоже показывают цели внизу.
- Трасса на время. Блоки Старт, Отметка и Финиш (вкладка творческого режима или `/give`) ставятся на свою постройку; стрелка на старте смотрит туда, куда бежать. Старт создаёт трассу, финиш и отметки привязываются к ближайшему старту (или к тому, что запомнил ключ трассы во второй руке).
  - Над каждым блоком ворота — зона, которую надо пересечь: ширина 1–32 поперёк направления блока, высота 1–16 над ним, по умолчанию 3×3. Ворота поворачиваются вместе с блоком. Размер задаётся ПКМ по блоку в творческом (ползунки), у старта там же имя.
  - Ворота видны полупрозрачными рамками в творческом или с ключом трассы в руке: старт зелёный, отметки голубые, финиш золотой.
  - Встал в ворота старта — таймер вверху экрана ждёт на нуле, вышел — пошёл. Отметки в любом порядке, все до финиша. Сорвался — Backspace: к последней отметке (время идёт) или на старт (таймер на нуль).
  - Лучшее время каждого игрока хранится на трассе. Таблица рекордов — ПКМ по старту или финишу или `/course top [имя]`. Ещё `/course list`, `/course leave`, для оператора `/course rename <имя>`.
  - Прыжки, рывки и перекаты на трассе учат ловкость в полтора раза быстрее, и немного сверху за каждую отметку и за финиш.
  - Трасса хранится отдельной структурой (id, ворота, отметки, рекорды): позже её сможет создать генерация мира, например небольшой данж вокруг. Сейчас трассы не генерируются.

## 0.8.7.2-alpha

**EN**
- The clan menu is now the mod menu. Key: K by default; also the button in the top left corner of Options, and Mods → Chakra & Jutsu → Config. Tabs: Clan, Screen (seal pictures with a preview, and switches for the crosshair hints), Blood (your own and your opponents', with a drop of the chosen colour), Keys.
- In the lotus pose the same key opens Techniques: what you have mastered at least to Genin, with the seals in order.
- Seal animals are redrawn: stern, black and white, each with one colour of its own. The snake is a cobra with a green hood, the tiger has an orange brow, the dog bright blue eyes, the rat yellow ones. The pixel hands are gone; animals and your own 3D arms remain.
- Kunai throws differ by rank again: Jonin throws from behind the head, Sannin sweeps crossed arms apart, God of Shinobi strikes from above.
- A locked-on throw now sends a kunai at every locked target as long as you have enough. Chakra in your eyes raises the number of targets: 5 without it, one more for every 5 chakra, with no upper limit.
- A kunai in the off hand is thrown first.
- A kunai no longer spins in flight; each one flies at its own angle.
- You can dash to a kunai stuck in a wall, above you too, and stand on it or jump off it.
- Chakra in a stuck kunai lasts as long as the kunai itself, 5 minutes instead of 1. Its glow and particles go out at the very moment you can no longer sense it or dash to it. The mark on it can be seen from the full dash range.
- Ghost crosshair: while Shift or Ctrl is held, a pale second crosshair leaves the centre and settles where a chakra jump or dash would land with the current portion. It follows the real flight: lifts over obstacles, walls, ceilings and a beginner's miss. With nothing to land on it turns into four corners.
- Throw + dash: when LMB in the kunai stance would throw and dash after it, the enemy is outlined and a small sign appears by the crosshair.
- Icons by the crosshair are small, pale and have no bright edges. The dash dots, the portion scale and the body figure look as they did before 0.8.7.1.
- The Shift hint appears whenever Shift would really carry you to a wall, a ceiling or a block, with no dash needed first.
- When you try Body Flicker and the legs do not hold enough chakra for it, they blink red on the body figure, twice and only then.
- Third-person view in the air combo: each fighter is seen from behind their own back, slightly to the side.
- New mode of the training dummy: it launches you, flies after you and strikes in the air, and uses uppercuts. Parry with RMB as each strike comes. After the combo it returns to its place.
- Teeth: any item except blocks can be held. The empty slot shows a rolled scroll. A held item is shown to the right of the hotbar.
- Sensing can be set with `/chakrajutsu level сенсорика` (or `sensing`). Its level raises how much chakra the eyes hold, and the more they hold, the farther and brighter you see chakra and feel it being used.
- Body Flicker behind an enemy's back: in third person (F5, both views) you now see the effect on yourself. The body streaks upwards and at once drops from above behind the enemy, all in a quarter of a second, and the camera glides after it. First person is unchanged.
- Fixed: for other players this effect was cut short, so the drop was missing, if the player had struck or been hit just before. It could also vanish when the server corrected the world time.
- Sharingan to try on, looks only: `/chakrajutsu eyes sharingan on` (and `off`, optionally with player names), operator level 2. The eyes glow in stepped pixels, the three tomoe turn and can be made out from afar, a fast turn of the head leaves a trail. Tomoe circle the eyes when you switch them on, and the eyes flash with every technique. Everyone sees them, on your clones too; you see your own in third person (F5). They give nothing in a fight yet.
- A second kunai can be thrown right after the first: the pause is 0.2 s, and a click made too early is remembered and goes off by itself. When the last kunai leaves your hands, the next one is drawn from the hotbar, then from the teeth. You stay in the stance while RMB is held, and every next throw works at any moment.
- The teeth key works in inventories and chests like the vanilla off-hand key: over an item it goes to the teeth and the old one takes its place, over an empty slot the held item goes there. Over the teeth slot itself, the off-hand key and the hotbar numbers swap with those slots.
- Fixed: standing on water on chakra counted as being in the air, so a Sannin threw every kunai at once. Throws from water, from a wall and from a ledge are now the same as from the ground.
- Training dummy: a new mode in which it neither defends nor attacks, only takes hits. What it is set to is written above its head, seen from 12 blocks and hidden during a fight.
- Fixed: a kunai thrown while standing on water started from under the water and missed the crosshair; one thrown in a jump or a fall could start too low as well. It now leaves from your eyes.
- Running along an uneven wall no longer jerks the screen. One-block bumps, pits and steps keep the camera level with the wall; it turns smoothly only on a real corner, ceiling or floor. The server no longer throws you back at block edges
- Narrow one-block pits in a wall or ceiling are stepped over
- On a wall or ceiling, chakra charging particles appear at your feet, body and hands
- Third person: the item always stays in the hand while running with chakra and hanging from a ledge, and armour sleeves follow the arms. While eating or drinking on the run, the hand goes to the mouth; a bow, crossbow or shield keeps its usual pose
- From a distance the sharingan drawing is slightly smaller; the glow is unchanged
- On a wall or ceiling and while hanging from a ledge, hand seals are formed with one hand and take twice as long; the other hand holds on or hangs down
- Fixed: legs vanished in third person when forming seals while hanging from a wall; leg and arm armour now follows the pose there
- God of Shinobi is now the very limit of a skill, for every skill: control, agility, speed, strength and the shinobi arts at 1.0 (was 0.97), chakra volume at 800 (was 750). There is nothing above it, and the separate "max" level is gone from `/chakrajutsu level`. God of Shinobi in agility always has all five air dashes. Volume growth near the limit no longer fades to nothing, so the limit can be reached
- Fixed: a dash to a stuck kunai landed up to a block beside it, and the ghost crosshair pointed there. The dash now goes to the kunai itself, at any skill level: onto it in the floor, on top of it in a wall, right up to it under a ceiling or leaves. The ghost crosshair stays on the kunai. Only if you cannot fit there do you land beside it
- You can dash to a kunai while falling, after running off an edge, and at any other moment in the air: release R, or press Ctrl + jump. It costs one air dash. The icon and the ghost crosshair show it. The faster you fall, the closer the kunai has to be; agility makes up for it smoothly, and from Jonin on falling no longer matters. Before, running off an edge blocked the dash, and Ctrl + jump did nothing in the air
- In the air, an enemy or a kunai no longer lights up from farther than the dash really reaches
- Kunai throws in first person are now clearly different: Jonin throws from the right temple forward, Sannin sweeps both hands apart, God of Shinobi strikes down across the whole screen. In third person the God of Shinobi throw ends lower
- `/chakrajutsu level`: shurikenjutsu can also be set by its full name, `shurikenjutsu` or `сюрикендзюцу`. Arts that do nothing yet, such as senjutsu, say so in the answer. Shurikenjutsu grown in play reaches your client at once, throws included
- A hard landing on chakra (a dash down or a fall of about eight blocks) throws up a ring of dust from the block and a heavy thud, stronger the faster you fall; everyone nearby sees and hears it. Your own camera shakes for a moment; the switch is in the mod menu, Screen tab. Ordinary jumps are unchanged
- Fixed: the journal crashed when a skill reached God of Shinobi.

**RU**
- Меню клана стало меню мода. Клавиша K по умолчанию; ещё оно открывается кнопкой в левом верхнем углу «Настроек» и через «Моды → Chakra & Jutsu → Настройки». Вкладки: «Клан», «Экран» (вид печатей сразу с картинками и переключатели подсказок у прицела), «Кровь» (своя и противников, рядом капля выбранного цвета), «Клавиши».
- В позе лотоса та же клавиша открывает «Техники»: всё, что освоено хотя бы до Генина, с печатями по порядку.
- Животные печатей нарисованы заново: строгие, чёрно-белые, у каждого один свой цвет. Змея — кобра с зелёным капюшоном, у тигра рыжий лоб, у собаки ярко-голубые глаза, у крысы жёлтые. Пиксельные руки убраны, остались животные и свои 3D-руки.
- Броски куная снова разные: Джонин бросает из-за головы, Санин разводит скрещенные руки, Бог шиноби бьёт с размаха сверху.
- Бросок со сведённым прицелом пускает кунай в каждую цель, на которой свёлся, пока хватает кунаев. Чакра в глазах даёт больше целей: без неё 5, и ещё по одной за каждые 5 чакры, без верхнего предела.
- Кунай из второй руки летит первым.
- Кунай не крутится в полёте: каждый летит под своим углом.
- К кунаю в стене можно рвануть, и к тому, что выше тебя тоже. На нём можно стоять и от него можно отпрыгнуть.
- Чакра в воткнутом кунае держится столько же, сколько лежит сам кунай: 5 минут вместо одной. Свечение и частицы гаснут ровно тогда, когда его больше нельзя почуять и рвануть к нему. Метку на нём видно со всего расстояния рывка.
- Призрачный прицел: пока зажат Shift или Ctrl, бледное второе перекрестье уходит из центра туда, куда приземлишься прыжком или рывком на чакре с нынешней порцией. Считает настоящий полёт: подъём над препятствиями, стены, потолки и промах новичка. Встать не на что — вместо перекрестья четыре уголка.
- Бросок с рывком: если ЛКМ в стойке с кунаем бросит его и рванёт следом, враг обведён, а у прицела появляется маленький значок.
- Значки у прицела маленькие, бледные и без ярких краёв. Точки рывков, шкала порции и схема тела выглядят как до 0.8.7.1.
- Подсказка Shift появляется всегда, когда Shift действительно унесёт к стене, потолку или блоку; рывок перед этим не нужен.
- Попробовал Шуншин, а чакры в ногах на него не хватило — ноги на схеме тела дважды мигнут красным. В остальное время не мигают.
- Вид от третьего лица в воздушном бою: у каждого из-за своей спины, немного сбоку.
- Новый режим тренировочного манекена: подбрасывает, взлетает следом и бьёт в воздухе, а ещё бьёт апперкотом. Отбивай ПКМ, когда летит удар. После серии он возвращается на место.
- Зубы: можно взять любой предмет, кроме блоков. В пустом слоте нарисован свёрнутый свиток. Предмет в зубах виден справа от хотбара.
- Сенсорику можно прокачать командой `/chakrajutsu level сенсорика` (или `sensing`). От неё растёт, сколько чакры помещается в глаза, а чем её там больше, тем дальше и ярче видно чужую чакру и чувствуется, как её используют.
- Шуншин за спину: от третьего лица (F5, оба вида) эффект теперь видно и на себе. Тело уносится вверх полосами и тут же падает сверху за спиной врага, всё за четверть секунды, а камера плавно едет следом. От первого лица всё по-прежнему.
- Исправлено: у других игроков этот эффект обрывался и падения сверху не было видно, если прямо перед этим игрок ударил или получил удар. Ещё он мог пропасть, когда сервер поправлял время мира.
- Шаринган на пробу, пока только внешний вид: `/chakrajutsu eyes sharingan on` (и `off`, можно добавить имена игроков), уровень оператора 2. Глаза светятся пиксельными ступенями, три томоэ вращаются и различимы издалека, за резким поворотом головы тянется след. При включении томоэ кружат вокруг глаз, а на каждой технике глаза вспыхивают. Видно всем, и на твоих клонах тоже; свои видно от третьего лица (F5). В бою они пока ничего не дают.
- Второй кунай можно бросить сразу после первого: пауза 0,2 с, а слишком ранний клик запоминается и срабатывает сам. Ушёл последний кунай из рук — следующий берётся из хотбара, потом из зубов. Пока ПКМ зажата, стойка держится, и следующий бросок срабатывает в любой момент.
- Клавиша зубов работает в инвентаре и сундуках, как ванильная клавиша второй руки: над предметом кладёт его в зубы, а прежний — на его место; над пустым слотом кладёт туда предмет из зубов. Над самим слотом зубов клавиша второй руки и цифры хотбара меняют его с этими слотами.
- Исправлено: стоящий на воде на чакре считался летящим, и Санин выбрасывал все кунаи разом. Теперь бросок с воды, стены и зацепа такой же, как с земли.
- Тренировочный манекен: новый режим, в котором он не защищается и не бьёт, а только принимает удары. Что он делает, написано у него над головой: видно с 12 блоков, в бою надпись скрыта.
- Исправлено: кунай, брошенный стоя на воде, вылетал из-под воды и мимо прицела; в прыжке и падении он тоже мог вылететь ниже, чем надо. Теперь он летит от глаз.
- Бег по неровной стене больше не дёргает экран. Выступы, ямки и ступеньки в один блок не поворачивают камеру; плавно она поворачивается только на настоящем углу, потолке и полу. Сервер больше не отбрасывает назад на краях блоков
- Узкие ямки в один блок на стене и потолке перешагиваются
- На стене и потолке частицы зарядки чакры появляются у ступней, тела и рук
- Вид от третьего лица: предмет всегда остаётся в кисти при беге на чакре и в зацепе, рукава брони идут за руками. Когда ешь или пьёшь на бегу, рука подносится ко рту; с луком, арбалетом и щитом поза обычная
- Издалека рисунок шарингана чуть меньше, свет прежний
- На стене, потолке и в зацепе печати складываются одной рукой и вдвое медленнее; вторая рука держится или опущена
- Исправлено: в зацепе за стену при складывании печатей в виде от третьего лица пропадали ноги; броня на руках и ногах там теперь повторяет позу
- Бог шиноби теперь — самый предел умения, у всех умений: контроль, ловкость, скорость, сила и искусства шиноби — 1,0 (было 0,97), объём чакры — 800 (было 750). Выше ничего нет, отдельный уровень «предел» из `/chakrajutsu level` убран. У Бога шиноби в ловкости всегда все пять рывков в воздухе. Рост объёма у предела больше не затухает совсем, так что до него можно дойти
- Исправлено: рывок к воткнутому кунаю ставил до блока в стороне от него, и туда же уходил призрачный прицел. Теперь рывок ведёт к самому кунаю при любой прокачке: в полу — прямо на него, в стене — встаёшь сверху, под потолком или листвой — вплотную к нему. Призрачный прицел стоит на кунае. Рядом ставит, только если там не поместиться
- К кунаю можно рвануть в падении, сбежав с края и вообще в любой момент на лету: отпустить R или нажать Ctrl + прыжок. Тратится один рывок в воздухе. Значок и призрачный прицел это показывают. Чем быстрее падаешь, тем ближе должен быть кунай; ловкость плавно это возмещает, и с Джонина падение уже не мешает. Раньше бег с края запрещал рывок, а Ctrl + прыжок в воздухе не делал ничего
- В воздухе враг и кунай больше не подсвечиваются дальше, чем рывок достаёт на самом деле
- Броски куная от первого лица теперь хорошо различаются: Джонин бросает от правого виска вперёд, Санин разводит обе руки, Бог шиноби бьёт сверху вниз через весь экран. В виде от третьего лица бросок Бога шиноби заканчивается ниже
- `/chakrajutsu level`: сюрикендзюцу можно задать и полным именем, `сюрикендзюцу` или `shurikenjutsu`. Искусства, которые пока ничего не дают (например, сендзюцу), говорят об этом в ответе. Выросшее в игре сюрикендзюцу сразу доходит до клиента, и броски меняются тут же
- Тяжёлое приземление на чакре (рывок вниз или падение примерно с восьми блоков) поднимает кольцо пыли из блока под ногами с глухим ударом, тем сильнее, чем быстрее падал; это видят и слышат все рядом. Своя камера коротко вздрагивает, выключатель — в меню мода, вкладка «Экран». Обычные прыжки прежние
- Исправлено: дневник вылетал, если умение дошло до Бога шиноби.

## 0.8.7.1-alpha

**EN**
- Training dummy for taijutsu. Place it like an armour stand and start a fight the usual way: right-click up close or dash at it. It fights by the same rules as a player: it gets the same marks, spends the same points and parries only in the window a person would have. Sneak + right-click with an empty hand switches what it does: defends, attacks or both. Sneak + right-click while holding an item changes its mastery, Academy to Sannin: the higher, the more it parries, the faster it reacts, and the more often it uses lines, strong strikes, uppercuts and counters. Its limbs get wounded, bleed and tremble. It never dies and is whole again two seconds after the fight, or at once with `/chakra heal` within 16 blocks. Sneak + punch with an empty hand picks it up. Recipe: wool on top, a hay block between sticks, a stick below.
- All of the mod's HUDs share the style of the taijutsu HUD: dark translucent plates, a bright edge, a soft glow, a flash when something is ready and a red shake when it is refused. Redone: the chakra orb and body figure, the portion bar, air dash cells, the crosshair marks, the tempo, kunai lock-on frames, the Shift hint, the wheel and the air combo. Still no digits.
- Seals in the wheel have pictures, with their names kept. Three looks in the mod settings: pixel animals (default), pixel hands, or your own arms in your own skin. The bottom right corner shows what left and right click do in the wheel.
- The chakra key pressed up to 0.4 s before the wheel closes now feeds the technique instead of the legs.
- Teeth: an item held in the mouth while you move returns to the hand 15 seconds after you stop, and the arm no longer sticks out as if still holding it. New teeth slot in the inventory and a key (Z by default): put a weapon, a tool or a scroll there yourself. The key swaps it with the item in your hand; right-click into the air with an empty hand takes it. Blocks are refused. The slot is saved, and it drops on death.
- Blood colour settings: your own, your opponents', and a switch to show the colour each opponent picked. Eight colours, any HEX colour, or no blood.
- Sensed chakra is easier to see: a darker, richer colour with a dark rim. From far away it shrinks no further than a small spark, and through walls it is paler. Charged kunai can be found on snow.
- The "you can dash here" mark now works on stuck kunai: black with a white edge, or black with a blue edge and glow if the kunai holds chakra.
- Tempo: you no longer hang above the ground. The fall is slightly slowed, the feet touch the ground or the wall, and then you jump. Tell us how it feels.
- While the tempo arrows are up, letting go of R performs the air dash again.
- A Shift icon by the crosshair shows that Shift will carry you to the nearest wall, even if you are not looking at it. An arrow replaces the sparks that marked where you land next to an enemy.
- Kunai never lock on without Shift, not even on a single enemy.
- Chakra portion (the mouse wheel while R is held) changes running speed too. Running on walls and ceilings is as fast as on the ground.
- Fixed: sometimes the character did not climb a one-block ledge it could reach.
- Fixed: a dash strike sometimes landed without dealing damage, when the target had been hit half a second earlier.

**RU**
- Тренировочный манекен для тайдзюцу. Ставится, как стойка для брони, а бой начинается как обычно: ПКМ вплотную или рывок к нему. Дерётся он по тем же правилам, что и игрок: видит те же метки, тратит те же очки и отбивает только в то окно, в которое успел бы человек. Shift + ПКМ пустой рукой меняет, что он делает: защищается, атакует или всё сразу. Shift + ПКМ с предметом в руке меняет умение, от ученика Академии до Санина: чем выше, тем чаще он отбивает, быстрее реагирует и чаще бьёт линиями, сильными ударами, апперкотом и контратакой. Части тела у него ранятся, кровоточат и дрожат. Он не умирает и через две секунды после боя снова цел, или сразу по `/chakra heal` в 16 блоках от него. Shift + удар пустой рукой — забрать. Рецепт: сверху шерсть, в середине сноп сена между палками, снизу палка.
- Все HUD мода теперь в стиле HUD тайдзюцу: тёмные полупрозрачные плашки, яркая кромка, мягкое свечение, вспышка, когда что-то готово, и красная дрожь при отказе. Переделаны шар чакры и схема тела, полоса порции, ячейки рывков, значки у прицела, темп, рамки сведения куная, подсказка Shift, колесо и воздушная серия. Цифр по-прежнему нет.
- У печатей в колесе появились картинки, подписи остались. В настройках мода три вида: пиксельные животные (по умолчанию), пиксельные руки или твои собственные руки в твоём скине. В правом нижнем углу подсказано, что в колесе делают ЛКМ и ПКМ.
- Впуск чакры, нажатый не раньше чем за 0,4 с до закрытия колеса, теперь идёт в технику, а не в ноги.
- Зубы: предмет, зажатый во рту на бегу, возвращается в руку через 15 секунд после остановки, и рука больше не выставлена вперёд, будто всё ещё его держит. Новый слот «в зубах» в инвентаре и клавиша (по умолчанию Z): туда можно самому положить оружие, инструмент или свиток. Клавиша меняет его с предметом в руке, ПКМ в воздух пустой рукой — взять. Блоки туда не кладутся. Слот сохраняется, при смерти предмет выпадает.
- Настройка цвета крови: своей, противников и переключатель «показывать цвет, выбранный противником». Восемь цветов, любой свой в HEX или совсем без крови.
- Чакру видно сенсорикой лучше: цвет темнее и насыщеннее, с тёмной кромкой. Издалека она не мельче небольшой искры, а сквозь стены бледнее. Заряженный кунай видно и на снегу.
- Значок «сюда можно рывком» теперь работает и на воткнутый кунай: чёрный с белой кромкой, а если в кунае есть чакра — чёрный с синей кромкой и свечением.
- Темп: персонаж больше не зависает над землёй. Падение чуть замедляется, ноги касаются земли или стены, и только потом он прыгает. Расскажи, как ощущается.
- Пока видны стрелки темпа, отпущенная R снова делает рывок в воздухе.
- Значок Shift у прицела показывает, что Shift унесёт к ближайшей стене, даже если ты на неё не смотришь. Вместо искр место, куда переместишься к врагу, показывает стрелка.
- Без Shift кунай не сводится никогда и ни на ком, даже на одном враге.
- Порция чакры (колесо мыши при зажатой R) меняет и скорость бега. По стенам и потолку бежишь так же быстро, как по земле.
- Исправлено: иногда персонаж не запрыгивал на блок, до которого доставал.
- Исправлено: удар с рывка иногда попадал без урона, если цель ударили за полсекунды до этого.

## 0.8.7-alpha

**EN**
- Taijutsu animations are redone from scratch. Arms and legs now bend at the elbow and knee; skins, armour and the held item bend with them. Fighters keep a guard between exchanges, always face each other and step on springy legs.
- Strikes: jab, cross and hook in turn, an uppercut, roundhouse, spinning, axe and front kicks along the line you draw, a launch kick and a kunai slash. The attacker holds the wind-up while the defender can still block, and the blow lands at the moment of damage or of the block.
- Defence: the block goes to where the strike came (head, body, side or leg). A missed strike snaps the head back, folds the body or buckles the leg. New poses for stun, the launch, air strikes and the slam. Everyone nearby sees all of it.
- New command `/chakra heal [targets]` (operator level 2, like the other `/chakra` commands): red (body) chakra to the maximum, all taijutsu wounds gone (the bleeding and the trembling stop at once), stun removed. Health is restored too: a hurt body cannot hold full body chakra. Without an argument it heals you, with a selector the targets, for example `/chakra heal @a`.
- Taijutsu launch (D) and uppercut (A): a short press is no longer lost. Presses are timed by the key event itself, up to 0.2 s, instead of once per tick. While the strike is recharging, its bar blinks red with a quiet click, so a refusal is visible.
- Air combo: Ctrl+Space after a launch now works. It was swallowed by the "no jumps in a fight" rule. The dash flies straight to the launched enemy wherever you look, for up to 1.5 s while they are in the air, and the air phase starts as you get close. It needs leg chakra; with none you are told so.
- Air combo: both fighters hang in the air instead of dropping out of the combo, the first strike has more time, and a kill or a Substitution in the middle of the combo can no longer crash the server.
- Kunai aim: without Shift a throw goes for one target only. A Sannin's jump throw and ricochet used to pick everyone around, and locks on several targets lingered after letting go of Shift.
- Kunai aim: from Jonin the stance alone locks onto the one enemy nearest the crosshair; before, below Sannin nothing locked without Shift. Shift is only for several targets. When the hit chance fails on a single target, the kunai flies where you look like a normal throw instead of being pushed aside on purpose.
- Kunai aim: the red frame no longer stays on screen after you put the kunai away; the lock itself is dropped at once too.
- Chakra dash while forming seals: Ctrl+Space takes you to the opponent, with S held (and chakra in the eyes) behind their back, and the seals already formed stay. The mouse drives the wheel and the camera stands still, so the crosshair does not have to be exactly on them: the visible opponent closest to where you look is taken (within 40°) and outlined. This also works inside a taijutsu fight, where Ctrl+Space used to be swallowed.
- Body Flicker by double press (W/A/S/D or Space) now needs legs at least half full of chakra. With less there is no flicker: a dull flash at the feet and a quiet click, and you move as usual. Body Flicker formed with the seal is unchanged.
- Hidden Mist: without chakra in the eyes nobody is highlighted in the mist or through it, your own mist included. No dash or strike outline, no kunai lock, no silhouettes of those gathering chakra, and nobody there is picked as a target. With chakra in the eyes all of it works; in someone else's mist the outline is dim, because only the owner of the mist can strike with a dash or go behind the back there.
- New key "Dispel clones only" (H by default, in the mod's key window): your clones vanish in smoke wherever they are, while your body chakra, mist and seals stay. G still dispels everything at once.
- Kunai aim: with the lock fully closed the hit chance is now 90% at Sannin (was 70%) and 100% at God of Shinobi, still 10% at Jonin, growing smoothly in between. The chance is for the aim: the kunai leads a moving target, but one who changes direction, deflects it or hides can still avoid it.
- Chakra jump is now always stronger than Minecraft's sprint-jumping, even for an Academy student with the smallest portion: at least 1.45 blocks high against 1.25 and 5.2 blocks far against 4.3 (with forward held, over level ground). Before, such a novice flew no farther than a plain sprint-jump. A running Ctrl+jump dash that would be shorter than this jump (weak legs, small portion) becomes the jump. Everyone jumps 0.15 block higher.
- Body Flicker behind an enemy no longer looks like a teleport to others. The figure is torn into vertical streaks and shoots upward, is nowhere for 0.2 s, then falls from above behind the opponent and lands softly; half a second in all. No smoke or whistle gives the new spot away at once. If you strike or get hit while still unseen, you appear immediately. Your own view is unchanged, and so are the other flickers.
- Dying from spending more chakra than you had life for has its own death message: "Name miscalculated their chakra" (in a fight, "...while fighting Name").

**RU**
- Анимации тайдзюцу переделаны с нуля. Руки и ноги теперь сгибаются в локте и колене, вместе с ними гнутся скин, броня и предмет в руке. Между ударами бойцы держат стойку, всегда стоят лицом друг к другу и пружинят на ногах.
- Удары: джеб, прямой и хук по очереди, апперкот, ногой по линии — сбоку, с разворота, топором и прямой, подброс ногой и разрез кунаем. Пока удар можно отбить, нападающий держит замах, а сам удар приходит в миг урона или блока.
- Защита: блок ставится туда, куда пришёл удар (голова, корпус, бок, нога). От пропущенного голова откидывается, корпус складывается или нога подкашивается. Новые позы оглушения, подброса, ударов в воздухе и добивания. Всё это видят все рядом.
- Новая команда `/chakra heal [цели]` (уровень оператора 2, как у остальных `/chakra`): красная (телесная) чакра до максимума, все раны от тайдзюцу сняты (кровь и дрожь прекращаются сразу), оглушение снято. Здоровье тоже восстанавливается: раненое тело не держит полную телесную чакру. Без аргумента — на себя, с селектором — на цели, например `/chakra heal @a`.
- Подброс (D) и апперкот (A) в тайдзюцу: короткое нажатие больше не теряется. Время берётся из самого нажатия клавиши (до 0,2 с), а не раз в тик. Пока удар откатывается, его полоска мигает красным с тихим щелчком: отказ теперь видно.
- Воздушная серия: Ctrl+пробел после подброса теперь работает, раньше его съедал запрет прыжков в бою. Рывок летит прямо к подброшенному, куда бы ты ни смотрел, до 1,5 с, пока тот в воздухе; при подлёте сразу начинается воздушный бой. Нужна чакра в ногах, если её нет — появится надпись.
- Воздушная серия: оба висят в воздухе и не выпадают из серии, на первый удар времени больше, а убийство или подмена посреди серии больше не могут уронить сервер.
- Прицел куная: без Shift бросок целится только в одного. Раньше бросок Санина в прыжке и рикошет брали всех вокруг, а сведение на нескольких держалось и после отпускания Shift.
- Прицел куная: с Джонина стойка сама сводится на одного врага, ближайшего к прицелу; раньше ниже Санина без Shift сведение не начиналось. Shift нужен только для нескольких целей. Если шанс попадания по одной цели не сработал, кунай летит по взгляду, как обычный бросок, а не уводится нарочно в сторону.
- Прицел куная: красная рамка больше не остаётся на экране, когда кунай убран; само сведение тоже сбрасывается сразу.
- Рывок на чакре во время складывания печатей: Ctrl+пробел уносит к противнику, с зажатой S (и чакрой в глазах) — ему за спину, а уже сложенные печати остаются. Мышь в это время водит колесо, камера стоит, поэтому держать прицел точно на нём не нужно: берётся видимый противник, ближайший к взгляду (в пределах 40°), он подсвечен контуром. Работает и в бою тайдзюцу, где Ctrl+пробел раньше не срабатывал.
- Шуншин двойным нажатием (W/A/S/D или пробел) теперь требует, чтобы ноги были заполнены чакрой хотя бы наполовину. Если меньше — переноса нет: тусклая вспышка у ступней и тихий щелчок, а ты движешься как обычно. Шуншин через печать не изменился.
- Туман: без чакры в глазах в тумане и сквозь него никто не подсвечивается, в своём тоже. Нет контура рывка и удара, прицел куная не сводится, силуэтов копящих чакру не видно, и целью там никто не берётся. С чакрой в глазах всё это работает; в чужом тумане контур тусклый, потому что бить с рывка и заходить за спину там может только хозяин тумана.
- Новая клавиша «Рассеять только клонов» (по умолчанию H, в окне клавиш мода): твои клоны исчезают в дыму, где бы ни были, а чакра в теле, туман и печати остаются. G по-прежнему рассеивает всё сразу.
- Прицел куная: с полностью сведённым прицелом шанс попасть теперь 90% на Санине (было 70%) и 100% у Бога шиноби, на Джонине по-прежнему 10%, между ними растёт плавно. Это шанс точного броска: кунай летит с упреждением, но тот, кто сменил направление, отбил его или спрятался, всё ещё может уйти.
- Прыжок на чакре теперь всегда сильнее обычных прыжков на бегу, даже у ученика Академии на самой малой порции: не ниже 1,45 блока против 1,25 и не короче 5,2 блока против 4,3 (с зажатой клавишей «вперёд», по ровному месту). Раньше такой новичок улетал не дальше обычного прыжка с разбега. Рывок с бега (Ctrl+прыжок), который вышел бы короче этого прыжка (слабые ноги, малая порция), становится прыжком. У всех прыжок выше на 0,15 блока.
- Шуншин за спину врага со стороны больше не выглядит телепортом. Фигура рвётся на вертикальные штрихи и уносится вверх, 0,2 с её нет нигде, потом она падает сверху уже за противником и мягко встаёт; всего полсекунды. Ни дыма, ни свиста, которые сразу выдали бы новое место, нет. Ударил или получил удар, пока тебя не видно, — появляешься сразу. Сам ты видишь всё как раньше, остальные мерцания не изменились.
- У смерти от перерасхода чакры своя надпись: «Имя не рассчитал(а) чакру» (в бою — «…в бою с Имя»).

## 0.8.6-alpha

**EN**
- Kunai thrown while standing on water (chakra water walking) now flies straight to the crosshair. Before, it dived down under the water: the throw added the thrower's vertical speed, and someone standing on water counts as not on the ground and always slightly falling. Now a kunai only takes over your horizontal speed.
- An item held in the teeth stays there. While you keep moving (running, jumping, dashing and so on), it no longer jumps back and forth between teeth and hand. Once you stop, it stays in the teeth for another 30 seconds and only then goes back to the hand. After forming seals, the item also stays in the teeth. Using it (hit, dig, use, throw, kunai stance) puts it back into the hand at once.
- Dash in the air has its own key now. By default it is still releasing the legs chakra key (R) in the air, as before. Give it another key in the mod's key settings and the dash happens when you press that key (using the chakra already in your legs), while releasing R no longer dashes.
- The mod's keys are no longer in Minecraft's Options > Controls > Key Binds, where many of them deliberately share LMB, RMB or Shift with Minecraft and showed up red. They have their own window instead: Mods > Chakra & Jutsu > Config, or the "Chakra & Jutsu keys..." button in Options > Controls. Click a key and press the new one (Esc unbinds), Reset puts it back. Only clashes between the mod's own keys are marked red, and not the ones meant to share a key. Keys are kept in config/chakrajutsu-keys.txt; the keys you had set before are carried over on first start. Mod keys work on top of Minecraft keys as before.
- Taijutsu: launch and air combo. New key "Taijutsu: launch kick" (D by default, in the mod's key window; a short tap is the kick, holding D is the usual step around the opponent): in taijutsu it puts a launch mark on the opponent's chin. The mark is violet-white, bigger and flickering, drawn over the others, and when defending it is taken first (it can be grabbed from a little further away). It is blocked like any other strike; blocked or not, the launch then waits for its long cooldown (20 s, a bit shorter with taijutsu; the violet bar under your points fills up while it recovers). Not blocked: a kick from below to the chin throws the opponent 4–6 blocks up (higher with taijutsu). Catch them within 1 second with the usual chakra dash to the enemy (Ctrl+Space); the fight does not end while they fly. Caught: both of you hang in the air and fall slowly, and the camera of both fighters eases out to the side in third person and stays still (no turning, against dizziness), then comes back. In the air there are no marks: the attacker presses attack in rhythm, every press is a strike (punch and kick in turn), up to 0.6 s between presses; the 4th is a strike down that slams the opponent into the ground for impact damage (more from greater height and taijutsu), while the attacker lands softly. Too slow with a press — the same strike down, at half strength. The defender can answer each strike by pressing the taijutsu defence key in time (a violet frame in the middle of the screen shrinks to the moment of the blow): in time — the strike is stopped; a blocked strike down ends the combo and the defender just falls. Pressing defence when no blow is coming locks it briefly. No body flicker in the air combo; a substitution prepared beforehand works as usual. New animations: rising kick, air strikes, the downward finisher; a trail behind the falling opponent, dust and block crumbs (or a splash) at the impact.
- Taijutsu: uppercut. New key "Taijutsu: uppercut" (A by default, a short tap; holding A is the step around). It puts the same flickering violet-white priority mark on the chin and shares the cooldown with the launch kick. Not blocked: the opponent is stunned for 1 second — cannot attack, defend (your marks cannot be blocked meanwhile) or move; they sway, sparks circle over the head, their screen darkens and swims at the edges. Substitution works as usual.
- Taijutsu defence: a defence press that blocked nothing (a miss, or no attack at all) locks defence for 0.4 s, the crosshair flashes red. Spamming right click no longer saves you. Defence points are unchanged.
- Taijutsu counter: repeat the attacker's line exactly with your defence line (same start, same end, same direction; a narrow tolerance, a bit wider with taijutsu) and besides blocking it you strike back at once: the attacker takes the hit in the same part of the body, with a short counter animation, a flash and its own sound. It costs you no point.
- New look for the taijutsu marks. A point is now a framed disc with a soft glow, an icon of the strike (fist, kunai, star for a strong one, arrow up for the launch kick and the uppercut) and a thin approach circle that grows brighter towards the moment of the blow; marks pop in. A line is a framed ribbon with a light running from start to end, a ring with an arrow at the start and an arrowhead at the end. Blocked — the mark bursts into a white ring and shards with a click; missed — it turns red, cracks and shakes; a counter — a golden flash. Your defence is blue: a fading trail behind the crosshair and a ribbon for the defence line. The points at the top are framed cells that fill smoothly and flash when a point is ready; the launch bar is styled the same way. Colours of strong, kunai, launch and uppercut marks are kept. All textures are the mod's own.

**RU**
- Кунай, брошенный стоя на воде (бег по воде на чакре), летит ровно в прицел. Раньше он уходил вниз под воду: бросок добавлял кунаю вертикальную скорость бросающего, а стоящий на воде считается «не на земле» и всё время чуть падает. Теперь кунай берёт от тебя только горизонтальную скорость.
- Предмет, взятый в зубы, там и остаётся. Пока продолжаешь двигаться (бег, прыжки, рывки и т. п.), он больше не дёргается туда-сюда между зубами и рукой. Остановился — ещё 30 секунд висит в зубах и только потом возвращается в руку. После печатей предмет тоже остаётся в зубах. Используешь его (удар, копание, использование, бросок, стойка с кунаем) — сразу достаётся в руку.
- У рывка в воздухе теперь своя клавиша. По умолчанию это по-прежнему отпускание клавиши чакры в ноги (R) в воздухе, как раньше. Назначишь другую в настройках клавиш мода — рывок будет по её нажатию (чакрой, что уже в ногах), а отпускание R рывка больше не делает.
- Клавиш мода больше нет в «Настройки → Управление → Привязки клавиш» Minecraft, где многие нарочно совпадают с ЛКМ, ПКМ или Shift и горели красным. У них своё окно: «Моды → Chakra & Jutsu → Настройки» или кнопка «Клавиши Chakra & Jutsu...» в «Настройки → Управление». Нажми на клавишу и затем новую (Esc — снять), «Сброс» вернёт по умолчанию. Красным отмечены только совпадения между клавишами самого мода, и не те, что нарочно на одной клавише. Клавиши хранятся в config/chakrajutsu-keys.txt; заданные раньше переносятся при первом запуске. Клавиши мода работают поверх клавиш Minecraft, как и раньше.
- Тайдзюцу: подброс и воздушная серия. Новая клавиша «Тайдзюцу: подброс ногой» (по умолчанию D, в окне клавиш мода; короткое нажатие — удар, удержание D — обычный шаг по кругу вокруг противника): в тайдзюцу она ставит метку подброса на подбородок противника. Метка фиолетово-белая, крупнее и мерцает, рисуется поверх остальных, а при защите берётся первой (её можно схватить чуть дальше обычного). Отбивается как обычный удар; отбили или нет — подброс уходит в долгий откат (20 с, с тайдзюцу чуть короче; пока он идёт, под очками заполняется фиолетовая полоска). Не отбили — удар ногой снизу в подбородок подбрасывает противника на 4–6 блоков (выше с тайдзюцу). Догони его за 1 секунду обычным рывком на чакре к врагу (Ctrl+пробел); пока он летит, бой не кончается. Догнал — оба зависаете и медленно падаете, а камера у обоих плавно уходит вбок, от третьего лица, и стоит неподвижно (не крутится, чтобы не кружилась голова), потом возвращается. В воздухе меток нет: нападающий жмёт атаку в ритм, каждое нажатие — удар (по очереди рукой и ногой), между нажатиями до 0,6 с; 4-е — удар вниз, противник с силой летит в землю и получает урон от удара (больше с высоты и с тайдзюцу), нападающий мягко приземляется. Не успел нажать — тот же удар вниз, но вдвое слабее. Защитник может ответить на каждый удар нажатием клавиши защиты тайдзюцу в такт (фиолетовая рамка по центру экрана сжимается к моменту удара): успел — удар погашен; погашенный удар вниз обрывает серию, и защитник просто падает. Нажал защиту, когда удара нет, — она ненадолго запирается. Шуншина в воздушной серии нет; заранее взведённая подмена срабатывает как обычно. Новые анимации: удар ногой вверх, удары в воздухе, добивание вниз; за падающим противником — шлейф, при ударе о землю — пыль и крошка блока (или брызги).
- Тайдзюцу: апперкот. Новая клавиша «Тайдзюцу: апперкот» (по умолчанию A, короткое нажатие; удержание A — шаг по кругу). Ставит на подбородок такую же мерцающую фиолетово-белую приоритетную метку, откат общий с подбросом ногой. Не отбили — противник оглушён на 1 секунду: не атакует, не защищается (твои метки в это время не отбить) и не ходит; он шатается, над головой искры, а у него экран темнеет и «плывёт» по краям. Подмена срабатывает как обычно.
- Защита в тайдзюцу: нажатие защиты, которое ничего не отбило (мимо или атаки не было), запирает защиту на 0,4 с, прицел вспыхивает красным. Спам ПКМ больше не спасает. Очки защиты не менялись.
- Контратака в тайдзюцу: повтори линию нападающего своей линией защиты точно (то же начало, тот же конец, то же направление; допуск узкий, с тайдзюцу чуть шире) — и кроме отбития сразу ударишь в ответ: нападающий получает удар в ту же часть тела, с короткой анимацией контратаки, вспышкой и своим звуком. Очко защиты не тратится.
- Новое оформление меток тайдзюцу. Точка — диск в рамке с мягким свечением, иконкой удара (кулак, кунай, звезда у сильного, стрелка вверх у подброса и апперкота) и тонким approach-кругом, который ярче к моменту удара; метки появляются с лёгким «выскоком». Линия — лента в рамке с бликом, бегущим от начала к концу, кольцом со стрелкой в начале и стрелкой в конце. Отбил — метка разлетается белым кольцом и осколками со щелчком; пропустил — краснеет, трескается и вздрагивает; контратака — золотая вспышка. Своя защита — синяя: гаснущий след за прицелом и лента линии защиты. Очки сверху — ячейки в рамках, заполняются плавно и вспыхивают, когда очко готово; так же оформлена полоска подброса. Цвета сильных ударов, куная, подброса и апперкота сохранены. Все текстуры свои.

## 0.8.5.1-alpha

Experimental build on top of 0.8.5, to compare with it. / Опытная сборка поверх 0.8.5 — для сравнения с ней.

**EN**
- Taijutsu marks are drawn as part of the interface, as in 0.8.4.1: they sit where the body part is on screen, and a mark that would go past the edge stays pressed against it.
- Sideways steps (A/D) in taijutsu go only in a circle around the opponent, at the slow taijutsu pace, the distance does not change. New: the camera no longer turns by itself while you circle — only the body moves, the view stays yours.

**RU**
- Метки тайдзюцу рисуются интерфейсом, как в 0.8.4.1: там, где на экране нужная часть тела, а метка, что ушла бы за край экрана, прижимается к краю.
- Шаг вбок (A/D) в тайдзюцу — только по кругу вокруг противника, так же медленно, расстояние не меняется. Новое: пока ходишь по кругу, камера сама больше не поворачивается — двигается только тело, взгляд под твоим управлением.
## 0.8.5-alpha

**EN**
- New technique: Substitution (Kawarimi). Seals: Ram → Boar → Ox → Dog → Snake. Once formed it stays ready for 15 seconds. The first blow that hits you in that time (weapon, arrow, kunai, technique, a mob's or a player's strike, an explosion; in taijutsu or out of it) does no damage: you instantly vanish backwards, away from where the blow came from, a few blocks to a free spot. If you carry a log (any wood), one log is left standing where you were and vanishes in smoke after a couple of seconds; without a log there is only smoke. In taijutsu the substitution also ends the fight. Small chakra cost; the more chakra and practice, the further you go. Learned and shown in the journal like the other techniques; a scroll exists too.
- Model skew after taijutsu fixed: heads stayed tilted, arms and legs shifted, the second skin layer drifted off the legs. Every body part is now reset to its normal pose before each frame, so no strike, block, tremble or dash pose is left on the model.
- Taijutsu animations are livelier and use the whole body: a wind-up before every strike, a fast strike with a slower return; the torso twists and the shoulder goes forward with the punch, the front leg steps in and the back leg pushes off, the free arm goes back for balance, the head follows the blow. A kick chambers the knee first, then the body turns on the support leg and leans away, with both arms out for balance. A kunai slash swings from behind the shoulder with a step. A block is a short crouch with the torso leaning in, forearms crossed in front of the face.
- The slash flash (the long glowing spindle) is only for line attacks. A kunai point attack (LMB) now gives a short four-pointed glint (about 0.15 s) instead.
- A broken body part trembles much less — barely noticeable.
- No ordinary jumps (spacebar) during taijutsu. Chakra jumps work as before.
- Kunai aim: several targets only while Shift is held, for everyone. Without Shift a Sannin's stance locks on one target only — the one closest to the crosshair — and earlier locks on others drop at once.

**RU**
- Новая техника: Подмена (Каварими). Печати: Баран → Кабан → Бык → Собака → Змея. Сложил — 15 секунд она наготове. Первый удар, что за это время по тебе попадёт (оружие, стрела, кунай, техника, удар моба или игрока, взрыв; в тайдзюцу и вне его), урона не наносит: ты мгновенно исчезаешь назад, прочь от удара, на несколько блоков, на свободное место. Если в инвентаре есть бревно (любого дерева), на твоём месте остаётся бревно и через пару секунд пропадает с дымом; бревна нет — только дым. В тайдзюцу подмена ещё и прерывает бой. Чакры тратит немного; чем больше чакры и опыта, тем дальше уходишь. Учится и видна в дневнике как другие техники, есть и свиток.
- Исправлен перекос моделей после тайдзюцу: голова оставалась наклонённой, руки и ноги сдвинутыми, второй слой скина съезжал с ног. Теперь перед каждым кадром все части тела возвращаются в обычную позу, и поза удара, блока, дрожи или рывка на модели не остаётся.
- Анимации тайдзюцу живее и задействуют всё тело: замах перед каждым ударом, быстрый удар и плавный возврат; корпус разворачивается и плечо уходит вперёд за ударом, передняя нога делает шаг, задняя толкается, свободная рука уходит назад для равновесия, голова идёт за ударом. Удар ногой — сперва колено к груди, потом разворот корпуса на опорной ноге с наклоном назад, руки в стороны. Разрез кунаем — взмах из-за плеча с шагом. Блок — короткий присед с наклоном корпуса, предплечья крест-накрест перед лицом.
- Вспышка-разрез (длинное светящееся веретено) — только при атаке линией. При атаке кунаем в точку (ЛКМ) вместо неё — короткий блик-звёздочка о четырёх лучах (около 0,15 с).
- Сломанная часть тела дрожит гораздо слабее — едва заметно.
- Во время тайдзюцу обычный прыжок (пробел) запрещён. Прыжки на чакре — как раньше.
- Прицел куная: несколько целей — только с зажатым Shift, у всех. Без Shift стойка Санина сводит прицел только на одну цель — ближайшую к прицелу, а прицел, сведённый раньше на других, сразу пропадает.
## 0.8.4.1-alpha

Experimental build on top of 0.8.4, to compare with it. / Опытная сборка поверх 0.8.4 — для сравнения с ней.

**EN**
- Taijutsu marks (yours and the opponent's: points, lines, rings, your defence line) are drawn as part of the interface, not in the world. They still sit where the body part is on screen, but a mark that would go past the edge of the screen (or behind you) stays pressed against the edge, so you always see every mark. You still aim with the centre of the screen and can turn the camera freely. The slash flash stays in the world.
- Sideways steps (A/D) are back in taijutsu, but only around the opponent: you walk in a circle around them at the same slow taijutsu pace, the distance does not change, and your view turns with the step so the opponent stays where they were on your screen. Forward and back work as before.

**RU**
- Метки тайдзюцу (свои и противника: точки, линии, кольца, своя линия защиты) рисуются интерфейсом, а не в мире. Они по-прежнему там, где на экране нужная часть тела, но метка, что ушла бы за край экрана (или за спину), прижимается к краю — все метки всегда видны. Водить так же центром экрана, камеру можно крутить. Вспышка разреза осталась в мире.
- В тайдзюцу вернулся шаг вбок (A/D), но только вокруг противника: идёшь по кругу вокруг него так же медленно, как ходишь в бою, расстояние не меняется, а взгляд поворачивается вместе с шагом, и противник остаётся на том же месте экрана. Вперёд и назад — как раньше.

## 0.8.4-alpha

**EN**
- Kunai slash: no more chain of dots. A slash is now a solid glowing white-and-ice-blue streak that flashes only at the moment of the cut (about 0.35 s): a small four-pointed glint, a bright point with a thin line, a spindle that swells to its brightest with tiny branching sparks at the sides, then it thins, dims, breaks into 2–3 short pieces and vanishes. Everyone nearby sees it on the body being cut; the defender sees it where their marks are. A slash that was not parried flashes red.
- Wounded body parts show on the body, for everyone: dark red drops seep from a wounded head, torso, arm or leg and fall to the ground; the worse the wound, the more and bigger the drops. A fully broken part trembles. No numbers or bars.
- Thrown at high speed and carried along uncontrollably (knocked back, sliding, skimming low over the ground or water): over water a trail of splashes, white foam and bubbles rises behind you, over blocks — crumbs of the block under you and dust. The faster, the thicker.
- Chakra running and chakra jumps no longer swing the arms: the arms stay pulled back and almost still, the body leans forward, the legs take short quick steps. Running on water with chakra counts too, even without sprinting. Without chakra the animation is vanilla.
- Taijutsu aim fixed: the mark of your attack now lies exactly under the crosshair on the opponent's body, also when you look down at them from close up. Before, it drew lower than the crosshair, sometimes under their feet. Marks also follow the body smoothly.
- Taijutsu line attack: start the line outside the opponent, near the body, and draw it into the part you want to hit or right through it. Only the part that crosses the body counts, and everything it crosses is hit. A line that never touches the body is no attack and costs no point. A point attack still has to be on the body.
- Attack points pile up past 3 strikes and 1 line, but every extra point comes slower than the one before (each about 1.5 times longer). How many you can hold grows smoothly with taijutsu: up to 6 strikes and 3 lines at Sannin. The extra points show as smaller boxes and line segments in the indicator.

**RU**
- Разрез кунаем больше не цепочка точек. Теперь это сплошной светящийся бело-голубой росчерк, и вспыхивает он только в момент удара (около 0,35 с): маленький блик о четырёх лучах, яркая точка с тонкой линией, веретено, которое разгорается до самого яркого с мелкими ветвящимися искрами по бокам, а потом истончается, тускнеет, рвётся на 2–3 обрывка и пропадает. Все рядом видят его на теле того, кого режут; защитник — там же, где свои метки. Неотбитый разрез вспыхивает красным.
- Раны частей тела видны на теле, всем: из раненой головы, тела, руки или ноги сочатся тёмно-красные капли и падают на землю; чем сильнее рана, тем их больше и они крупнее. Полностью сломанная часть тела подрагивает. Без цифр и полосок.
- Когда тебя на большой скорости неуправляемо несёт (отбросило, скользишь, летишь низко над землёй или водой): по воде за тобой полосой встают брызги, белая пена и пузыри, по блокам — крошка блока под тобой и пыль. Чем быстрее, тем гуще.
- Бег и прыжки на чакре больше не раскачивают руки: руки отведены назад и почти неподвижны, корпус наклонён вперёд, ноги — коротким частым шагом. Бег по воде на чакре — тоже, даже без спринта. Без чакры анимация ванильная.
- Прицел в тайдзюцу исправлен: метка твоей атаки ложится ровно под прицел на теле противника, и когда смотришь на него сверху вблизи. Раньше она рисовалась ниже прицела, бывало — под ногами. Метки теперь плавно идут за телом.
- Атака линией: линию начинают снаружи противника, рядом с телом, и ведут к той части тела, которую хотят ударить, или насквозь. В счёт идёт часть, что прошла по телу, и задето всё, через что она прошла. Линия, не коснувшаяся тела, — не атака, очко не тратится. Точка по-прежнему только по телу.
- Очки атаки копятся больше 3 ударов и 1 линии, но каждое следующее сверх них — дольше предыдущего (примерно в 1,5 раза). Сколько можно накопить, плавно растёт с тайдзюцу: у Санина до 6 ударов и 3 линий. Запасные очки — квадратики и отрезки помельче в индикаторе.

## 0.8.3-alpha

**EN**
- Kunai and dashes: with a kunai in hand but no stance, LMB on a highlighted enemy is the usual dash strike, the kunai stays in hand. In the stance (RMB or charging the kunai) there are no dashes until you throw. In the stance, LMB on an enemy within dash reach throws the kunai and dashes after it, and this dash always starts taijutsu: the fight begins within 4 blocks, and it does not end on distance while the dash is still flying (up to 3 s). The defender gets two marks: the kunai and the strike. LMB in the stance without such an enemy is a plain throw.

**RU**
- Кунай и рывки: с кунаем в руке без стойки ЛКМ по подсвеченному врагу — обычный рывок с ударом, кунай остаётся в руке. В стойке (ПКМ или зарядка куная) рывков нет, пока не бросишь. В стойке ЛКМ по врагу в дальности рывка — бросок куная и рывок следом, и этот рывок всегда начинает тайдзюцу: бой начинается уже в 4 блоках и не кончается из-за расстояния, пока рывок летит (до 3 с). У защитника две метки: кунай и удар. ЛКМ в стойке без такого врага — просто бросок.

## 0.8.2-alpha

**EN**
- The same player can scare you with their chakra (darkness, heartbeat) at most once every 10 minutes. They can still press harder meanwhile, without a new scare. The timer is kept per pair and survives relogging.
- With a kunai in hand, RMB is only the stance and never starts taijutsu. LMB while a dash to a player is available throws the kunai at them and dashes after it: the defender has to block both the kunai and the strike.
- Taijutsu: a strong attack has its own colour (orange), and a strong attack with a kunai is bright yellow and bigger. Your own attack shows to you as a translucent green dot or line until it is blocked or lands.
- Taijutsu defence: a point is picked before a line lying under it. Drag the crosshair while holding defence to draw a defence line: on release it blocks the matching enemy line and every point it passed through.
- The smallest chakra portion per move (mouse wheel while holding R) is now the same tiny amount at every level, God of Shinobi included: a jump only a little higher than a normal one, a short dash between branches. The wheel has twice as many steps down, and they get finer near the bottom.
- A parried kunai (stance or taijutsu) now flies off as fast as it came in, never slower than a hand throw. Before, a taijutsu parry could send it off several times slower.
- While you hold the kunai stance (RMB), no dashes: no R dash in the air, no Ctrl+jump dash, no flicker, no strike from the air. Throwing the kunai lifts this; LMB on a highlighted enemy still throws and dashes after the kunai.
- Meditation (still in a crouch, lotus or the concentration seal) heals the body faster: red chakra builds three times faster, taijutsu wounds heal four times faster, and when fed, health slowly comes back even without the seal.
- Taijutsu animations, seen by everyone: a point is a punch (straight to the head, up into the body, low with a lean to the legs), a line is a kick along the line, with a kunai it is a slash along the line, not a stab. A parry is a forearm block.
- A kunai slash first shows as a white ragged cut; it can be parried 0.5 s later, and its window is longer by the same time.
- A missed attack turns red and lands 0.5 s later. If you leave the fight in that time, it misses. A line that hits gives the camera a light push (can be turned off in the mod settings).
- Threat vignette: someone holding the kunai stance and looking your way (within 18°) gives a faint red vignette; locking onto you makes it stronger; a throw at you flares it fully with black ragged streaks and a sound. You feel it up to 24 blocks, 36 with chakra in the eyes; locking reaches 32 blocks, 48 with chakra in the eyes. Clanmates show white streaks.
- Charging a kunai with chakra puts you in the throwing stance: the pose, locking onto targets, the threat vignette for others, the parry window and no dashes, as with RMB. The throw is as before.
- Sannin and above always throw like Itachi: arms crossed in front of the face, then flung apart, on the ground and in the air. Before, aiming up they used Jonin's overhead throw and otherwise a plain overhead throw; the crossed-arm fan was only in the air or with locks. The kneel after the fan is only after a throw in a jump.
- Tempo: the free bounce has its own key, "Tempo bounce" (LMB by default). Pressing jump in the tempo window instead bounces on leg chakra, no weaker than the last one; with no leg chakra it is the usual 95% bounce.

**RU**
- Один и тот же игрок пугает тебя своей чакрой (тьма, стук сердца) не чаще раза в 10 минут. Давить сильнее он может и в это время, но без нового испуга. Время отдельное для каждой пары и сохраняется при перезаходе.
- С кунаем в руке ПКМ — только стойка, в тайдзюцу не входит. ЛКМ, когда доступен рывок к игроку, — кунай в него и рывок следом: защитнику надо отбить и кунай, и удар.
- Тайдзюцу: сильная атака своего цвета (оранжевая), сильная с кунаем — ярко-жёлтая и крупнее. Свою атаку видишь сам — полупрозрачной зелёной точкой или линией, пока её не отбили или она не попала.
- Защита в тайдзюцу: точка берётся раньше линии под ней. Зажал защиту и повёл прицел — линия защиты: на отпускании она отбивает совпавшую линию противника и все точки, через которые прошла.
- Самая малая порция чакры на движение (колесо при зажатой R) теперь одна и та же крохотная на любом уровне, даже у Бога шиноби: прыжок чуть выше обычного, короткий рывок между ветками. Шагов колеса вниз вдвое больше, и у низа они мельче.
- Отбитый кунай (стойкой или в тайдзюцу) теперь уходит так же быстро, как прилетел, и не медленнее броска рукой. Раньше в тайдзюцу он мог улетать в несколько раз медленнее.
- Пока держишь стойку с кунаем (ПКМ), рывков нет: ни R в воздухе, ни Ctrl+прыжок, ни мерцание, ни удар с налёта. Бросил кунай — снова можно; ЛКМ по подсвеченному врагу по-прежнему бросает кунай и делает рывок следом.
- В медитации (неподвижно в приседе, в лотосе или с печатью концентрации) тело восстанавливается быстрее: красная чакра копится втрое быстрее, раны тайдзюцу заживают вчетверо быстрее, а сытому понемногу возвращается здоровье и без печати.
- Анимации тайдзюцу, их видят все: точка — удар рукой (в голову — прямой, в тело — снизу, в ноги — низкий с наклоном), линия — удар ногой по ходу линии, с кунаем — разрез вдоль линии, а не укол. Отбил — блок предплечьями.
- Разрез кунаем сперва виден белой рваной линией; отбить его можно через 0,5 с, и окно на столько же длиннее.
- Пропущенная атака краснеет, а урон приходит через 0,5 с. Вышел за это время из боя — удар мимо. Попавшая линия слегка толкает камеру (отключается в настройках мода).
- Виньетка угрозы: кто-то держит стойку с кунаем и смотрит в твою сторону (до 18°) — слабая красная виньетка; свёл на тебя прицел — сильнее; бросил в тебя — вспышка во всю силу, чёрные рваные полосы и звук. Чуешь это до 24 блоков, с чакрой в глазах до 36; прицел сводится до 32 блоков, с чакрой в глазах до 48. Свои по клану — белые штрихи.
- Зарядка куная чакрой ставит в стойку для броска: поза, сведение прицела, виньетка угрозы у других, окно отбивания и запрет рывков — как от ПКМ. Бросок — как раньше.
- Санин и выше всегда бросают как Итачи: руки скрещены перед лицом и резко разводятся, на земле и в воздухе. Раньше, целясь вверх, они бросали как Джонин, иначе — просто сверху вниз, а веер из скрещённых рук был только в воздухе или при сведении. Присед на колено — только после броска в прыжке.
- Темп: у бесплатного отскока своя клавиша «Отскок в темпе» (по умолчанию ЛКМ). Прыжок в окне темпа — отскок на чакре ног, не слабее прошлого; чакры в ногах нет — обычный отскок на 95%.
## 0.8.1-alpha

**EN**
- Taijutsu: attack is LMB again, defence is RMB. The key names changed too, so the new defaults apply even if 0.8.0 saved the old ones.
- Taijutsu marks are flat round sprites that always face you. A point mark's ring closes in as time runs out. A line is a chain of dots, big and bright at the start and small at the end, so you can see where to begin. Lines stay at least 0.8 s and are shorter: about half a torso for a novice, up to one block at Sannin.
- You can only attack the opponent's silhouette: head, torso with arms, legs. Off the body there is no attack and no point is spent.
- Mirroring fixed: a hit on your left shoulder shows on your left, on the attacker's right shoulder.
- The dash entry no longer hits at once: the first strike comes as a mark you can block.
- A kunai thrown at your taijutsu opponent hangs in front of them as a separate "kunai" mark. Block it and it flies where you look, spread by kenjutsu. Miss it and it hits in full and wounds. After throwing and dashing in, the defender has to block both.
- The attack points indicator is bigger and sits at the top of the screen. Field of view narrows a little during taijutsu. Walking during taijutsu is half speed, with no sprinting.
- Taijutsu no longer turns your camera to the opponent after an attack. In the air, LMB is the dodge again, as it is outside a fight.
- Fixed a crash when a taijutsu hit killed a player.
- Locking onto several targets: below Sannin, hold the stance and Shift. Sannin locks on with the stance alone. A plain defensive stance no longer shows red streaks to others.
- You turn upside down while charging a kunai only when there are more than 5 blocks of air below you.
- Sannin's fan in a jump hits everyone around whose chakra they see, including behind them, thrown backhand over the shoulder for those behind. Kunai from the hotbar are split between several throws per jump: one at Jonin, up to three at Sannin.
- The red strike mark at the crosshair now shows whenever a dash to an enemy is available, not only in tempo.
- Several kunai from one throw leave one after another, every 0.1 s, not all at once.

**RU**
- Тайдзюцу: атака снова на ЛКМ, защита на ПКМ. Названия клавиш тоже поменялись, поэтому новые клавиши по умолчанию работают, даже если 0.8.0 сохранила старые.
- Метки тайдзюцу — плоские круглые значки, всегда повёрнутые к тебе. Кольцо у метки-точки сжимается, пока уходит время. Линия — цепочка точек: у начала крупные и яркие, к концу мелкие, так видно, откуда вести. Линию видно не меньше 0,8 с, и она короче: у новичка примерно в полкорпуса, у Санина до блока.
- Атаковать можно только по силуэту противника: голова, тело с руками, ноги. Мимо силуэта атаки нет, очко не тратится.
- Зеркальность исправлена: удар в твоё левое плечо виден слева от тебя, на правом плече нападающего.
- Вход в бой рывком больше не бьёт сразу: первый удар приходит меткой, его можно отбить.
- Кунай, брошенный в противника по тайдзюцу, повисает перед ним отдельной меткой «кунай». Отбил — кунай летит туда, куда смотришь, с разбросом по кендзюцу. Не отбил — полный урон и рана. После броска с рывком защитнику придётся отбивать оба.
- Индикатор очков атаки крупнее и вверху экрана. В тайдзюцу поле зрения немного уже. Ходьба в бою вдвое медленнее, бега нет.
- Тайдзюцу больше не поворачивает камеру к противнику после атаки. В воздухе ЛКМ снова отскок, как вне боя.
- Исправлен краш, когда удар в тайдзюцу убивал игрока.
- Прицел на несколько целей: до Санина — стойка и Shift, Санин сводит одной стойкой. Обычная защитная стойка больше не показывает другим красные штрихи.
- Переворот вниз головой при зарядке куная — только если под тобой больше 5 блоков пустоты.
- Красный значок удара у прицела теперь виден всегда, когда доступен рывок к врагу, а не только в темпе.
- Несколько кунаев одного броска вылетают по очереди, раз в 0,1 с, а не разом.
- Веер Санина в прыжке бьёт по всем вокруг, чью чакру он видит, в том числе за спиной: туда кунай уходит рукой из-за спины. Кунаи из хотбара делятся на несколько бросков за прыжок: у Джонина один, у Санина до трёх.
## 0.8.0-alpha

**EN**
- Academy movement is slow enough that you can't get into tempo at all: tempo opens at the Genin mark in Speed.
- The mouse wheel can make the chakra portion smaller from the very start: you can slow down even at the Academy. A bigger portion still opens at the Chunin mark in control.
- Wall-walking practice: below the Genin mark in control your feet slip off the wall after a moment. Each try teaches control, more the higher you got. While slipping, hit the wall with a kunai (LMB): a notch stays on the block for a minute, and the next try teaches 1.5 times more.
- A new rank above Sannin: God of Shinobi. `/chakrajutsu level` knows it too (`god`, numbers up to 6).
- Two more Russian language options: as in the 2x2 dub and as in the Ancord dub. Only names change; the rest of the game stays in regular Russian.
- Throwing a kunai now depends on shurikenjutsu: a novice whips it backhand from under the other shoulder (like Naruto); from Jonin, aiming up, it goes overhead (like Asuma); a Sannin throws top-down (like Sasuke and Itachi).
- Charging a kunai in the air (stance or hand seal) flips you upside down.
- From the Jonin mark, holding the stance locks onto everyone in front of you: a red frame closes on each target, and the target sees red strokes from your side. The throw sends one kunai per target from the hotbar. Hit chance grows from 10% at Jonin to 70% at Sannin.
- Sannin in the air with more than one kunai in the hotbar fans all of them between the fingers and throws them at once, then lands in a low crouch on one knee with both hands on the ground. A flying kunai now spins.
- Sannin with at least 2 kunai in the hotbar hits a player behind cover whose chakra they can see: the second kunai strikes the first mid-air and ricochets it to the target.
- A deflected projectile goes where you aim, with a spread set by kenjutsu: anywhere ahead for a novice, a few degrees at Chunin, dead on at Sannin.
- Taijutsu: close combat between two players. Start with RMB on a player at arm's length, or RMB instead of LMB when a dash to them is available. Attack (RMB) at a body part, hold for a strong attack, drag a straight line to kick or slash across. Defend (LMB) by hitting the mirrored mark in time. Attack points come every 2 s, a line point every 5 s. Hits wound body parts: arms charge and seal slower, legs charge, run and jump slower, the torso takes more damage, the head more still. No healing, chakra regen or hunger during the fight. Keys are rebindable.
- Shinobi arts: a new journal page and `/chakrajutsu level` entries for ninjutsu, genjutsu, taijutsu, kenjutsu, shurikenjutsu and the rest of the canon arts. Taijutsu, kenjutsu and shurikenjutsu work; the others are placeholders for now.
**RU**
- На Академии движения такие медленные, что в темп не войти вовсе: темп открывается с метки Генина в Скорости.
- Колесо мыши уменьшает порцию чакры с самого начала: замедлиться можно и на Академии. Увеличивать её по-прежнему можно с метки Чунина в контроле.
- Тренировка ходьбы по стенам: ниже метки Генина в контроле ступни через миг соскальзывают со стены. Каждая попытка учит контроль, тем больше, чем выше поднялся. Соскальзывая, ударь по стене кунаем (ЛКМ): на блоке на минуту останется зарубка, а следующая попытка научит в полтора раза сильнее.
- Новый ранг выше Санина: Бог шиноби. Команда `/chakrajutsu level` тоже его знает (`бог`, числа до 6).
- Ещё два варианта русского языка: как в озвучке 2x2 и как в озвучке Анкорда. Меняются только названия, остальная игра на обычном русском.
- Бросок куная зависит от сюрикендзюцу: новичок хлещет тыльной стороной из-под другого плеча (как Наруто); с Джонина, целясь вверх, бросает из-за головы (как Асума); Санин бросает сверху вниз (как Саске и Итачи).
- Заряжаешь кунай в воздухе (стойка или печать руки) — летишь вниз головой.
- С метки Джонина, пока держишь стойку, прицел сводится на всех, кто перед тобой: на каждой цели сжимается красная рамка, а цель видит красные полосы с твоей стороны. Бросок пускает по кунаю из хотбара в каждую цель. Шанс попасть растёт от 10% на Джонине до 70% на Санине.
- Санин в воздухе, если в хотбаре больше одного куная, держит их все веером между пальцами и бросает разом, а потом приземляется в низкий присед на одно колено, руками в землю. Летящий кунай теперь вращается.
- Санин с минимум двумя кунаями в хотбаре попадает в игрока за укрытием, если видит его чакру: второй кунай бьёт в первый в воздухе, и тот рикошетом летит к цели.
- Отбитый снаряд уходит в прицел с разбросом по кендзюцу: у новичка куда попало спереди, у Чунина на несколько градусов, у Санина ровно.
- Тайдзюцу: бой вплотную двух игроков. Начать — ПКМ по игроку вплотную или ПКМ вместо ЛКМ, когда доступен рывок к нему. Атака (ПКМ) — по части тела, долгое нажатие — сильная, провести прямую — удар ногой или кунаем поперёк. Защита (ЛКМ) — успеть нажать зеркальную метку. Очко атаки раз в 2 с, очко линии раз в 5 с. Попадания ранят части тела: руки медленнее заряжаются и складывают печати, ноги медленнее заряжаются, бегают и прыгают, по телу урон больше, по голове ещё больше. В бою нет лечения, восстановления чакры и голода. Клавиши переназначаются.
- Искусства шиноби: новая страница дневника и строки в `/chakrajutsu level` — ниндзюцу, гендзюцу, тайдзюцу, кендзюцу, сюрикендзюцу и остальные искусства канона. Работают тайдзюцу, кендзюцу и сюрикендзюцу, остальные пока заглушки.## 0.7.5-alpha

**EN**
- Clones no longer stare at you: they watch your enemy, and when there is none they guard, each looking outward its own way. Right after they appear and while you form seals they look where you look.
- Beginners move on chakra three times slower than before: jumps, dashes and Body Flicker start short and grow with speed. At the Jonin mark and above nothing changes.
- First person: a weapon held in the teeth lies right under your face, seen from above, instead of hanging in front of you like a flat icon.
- Kunai: hold RMB for the guard stance and press LMB in it to throw; the arm goes behind the head and whips forward in an arc. Releasing RMB just leaves the stance.
- New hidden skill, Shurikenjutsu: it grows from kunai throws, hits and deflected projectiles. A beginner has to time the stance to deflect a projectile; the window grows with the skill, and at the Sannin mark the stance deflects for as long as you hold it. Throws also get faster and more accurate.
- Opening the seal wheel ends the stance. Keep holding RMB and you form the concentration seal.
- Kunai are flat textures again, not a 3D model. Anyone can pick up a stuck kunai, yours too.
- A charged kunai can only be thrown while you are charging it: hold LMB to charge, press RMB to throw. Let go of LMB and its charge fades in half a second.
- A charged kunai stuck in a block keeps some chakra for about a minute: with chakra in your eyes you sense it from afar, even through a wall.
- You sense flying kunai: red strokes flash on the side it comes from, white ones if a clan member threw it. A plain kunai is sensed within 10 blocks, a charged one from much farther.
- You can dash to a stuck kunai. If it still holds chakra, you reach it from up to three times farther away.
- Weapons hold their own chakra, apart from your hand: form the hand seal with a weapon and the weapon is charged. Its icon fills with blue next to the body scheme, and the weapon stays in your hand instead of your teeth. Put the weapon away and the charge is gone.
- Hanging on a wall or under a block: Space dashes away, letting go of Shift just drops you.
- Flying at a wall so fast that it would hurt, the tempo vignette is red instead of blue: push off in time.
- Clones wear your armour and sit down to meditate with you. Armour follows the bent legs in meditation instead of sinking into the ground.
- Much more steam when a fireball burns over water.
- If only chakra in the eyes is missing for a dash strike, the target gets a dim outline and a hint tells you so. You can turn it off in the mod settings.

**RU**
- Клоны больше не пялятся на тебя: смотрят на твоего противника, а если его нет — сторожат, каждый глядит наружу в свою сторону. Сразу после появления и пока ты складываешь печати — туда же, куда ты.
- Новичок движется на чакре втрое слабее прежнего: прыжки, рывки и Шуншин сначала короткие и растут со скоростью. С метки Джонина всё как было.
- Вид от первого лица: оружие в зубах лежит под самым лицом, видно его сверху, а не висит перед тобой плоской иконкой.
- Кунай: держишь ПКМ — защитная стойка, ЛКМ в ней — бросок: рука уходит за голову и по дуге хлещет вперёд. Отпустил ПКМ — просто вышел из стойки.
- Новый скрытый навык, Сюрикендзюцу: растёт от бросков куная, попаданий и отбитых снарядов. Новичку надо поймать миг, чтобы отбить снаряд стойкой; с навыком окно растёт, а с метки Санина стойка отбивает всё время. Бросок тоже становится быстрее и точнее.
- Меню печатей снимает стойку. Держишь ПКМ дальше — складываешь печать концентрации.
- Кунай снова плоская текстура, а не 3D-модель. Воткнутый кунай может подобрать любой, твой тоже.
- Заряженный кунай можно бросить, только пока заряжаешь: держишь ЛКМ — заряд, нажал ПКМ — бросок. Отпустил ЛКМ — заряд гаснет за полсекунды.
- Заряженный кунай, воткнутый в блок, ещё около минуты хранит чакру: с чакрой в глазах его чувствуешь издалека, и сквозь стену.
- Летящий кунай чувствуется: с той стороны, откуда он летит, вспыхивают красные полосы, а если бросил соклановец — белые. Простой — за 10 блоков, заряженный — намного дальше.
- К воткнутому кунаю можно сделать рывок. Если в нём осталась чакра — до трёх раз дальше.
- Заряд оружия теперь отдельный от руки: печать руки с оружием заряжает само оружие. Рядом со схемой тела его значок, он наполняется синим, а само оружие остаётся в руке, не в зубах. Убрал его из рук — заряд пропал.
- Зацеп за стену или под блоком: пробел — рывок, отпустил Shift — просто падаешь.
- Летишь в стену так быстро, что без отскока будет больно, — виньетка темпа красная, а не синяя: успей оттолкнуться.
- На клонах твоя броня, и медитировать они садятся вместе с тобой. Броня в медитации лежит по согнутым ногам и не уходит под землю.
- Пара от огненного шара над водой намного больше.
- Если для рывка с ударом не хватает только чакры в глазах, цель обведена тускло и об этом говорит подсказка. Её можно выключить в настройках мода.

## 0.7.4-alpha

**EN**
- In meditation the seal wheel shows how well you know each seal instead of forming them.
- Fireball is a little weaker in mist: mist is water.
- A fireball that touches water or mist gives off a bit of steam.
- Lightning Strike that hits water or mist electrifies the area for a few seconds: everyone inside is hurt, you too.
- Clones with high mastery: you slip a step or two aside with the usual clone puff, and a clone quietly takes your place, so it looks like you never moved.
- The more agile and the stronger your body, the longer you hang on a block: about 2.5 seconds for a beginner, up to three times that. Bodily strength is a new hidden skill that grows from close combat, wounds and hanging.
- Dispelled or expired mist tears into shreds that fly apart.
- A fireball blown into mist burns away part of the time it has left.
- Chakra in your legs, fist or torso is sensed from farther away. With chakra in your own eyes you see exactly which limbs an enemy has charged.
- With chakra in your eyes you also see enemy chakra through walls, dimmer than in plain sight. Someone with no charged limbs barely glimmers, and only up close.
- Dash strikes and getting behind an enemy (dash or Body Flicker with S) now need chakra in your eyes and use some of it. Without it the target is not outlined. Dashing up to an enemy's front still works without it.
- Hold the chakra key and add Left Alt to fill your legs and eyes at the same time.
- From the Chunin mark of control, the mouse wheel changes how much chakra one move takes while you hold the chakra key: more for stronger and faster jumps and dashes, less to make the chakra last. The range widens with control.
- Kunai: a new look with a real 3D model, the same for Kiriko's.
- Holding RMB with a kunai puts you in a guard stance; a throw pulls it in and then snaps the arm out.
- Thrown kunai stick in blocks at different angles.
- Weapons and tools are held in the teeth by the handle, and a kunai edge-on.
- Bodily strength now hits: up to twice the damage in close combat, a second row of hearts and 15% less damage taken. It all grows gradually.
- Leg weights: worn instead of leggings, crafted from leather and iron. They always slow you down, but up to Genin agility and speed train one and a half times faster in them; by Chunin the gain is gone.
- You can meditate sitting on water. In the mountains and in rare biomes meditation works 20% better.
- Looking down in meditation you see your torso too, and your legs sit closer.
- Chakra in your torso lets you hold your breath much longer, and slowly runs out.
- A kunai charged with chakra flies faster and hits harder because of its speed.
- At high speed dust flies up behind you, or spray on water, unless you are braking with Shift.
- Keeping speed in chakra jumps is now a skill: a beginner loses it through the whole jump, a Genin only while falling, a Chunin not at all.
- Bouncing off a wall or a hold with a block right above no longer bumps your head: you fly out under it at full speed.
- Jumping or dashing up flush against a wall takes you up along it, and block corners no longer catch your head.
- Wall walking carries on to neighbouring blocks, around inner and outer corners.
- Running up a wall, press Jump to dash farther up without leaving it.
- For operators: `/chakrajutsu level` sets skill levels, all at once or one by one, by rank name or number.
- Both the server and all players need 0.7.4; it does not connect to older versions.

**RU**
- В медитации колесо печатей показывает, насколько ты владеешь каждой печатью, а не складывает их.
- Огненный шар в тумане немного слабее: туман — это вода.
- Огненный шар, коснувшись воды или тумана, даёт немного пара.
- Удар молнии по воде или туману на несколько секунд создаёт зону, где бьёт током всех внутри, и тебя тоже.
- Клоны при высоком владении: ты сам смещаешься на шаг-другой в сторону с обычным дымком появления, а на твоём месте без эффектов встаёт клон, и кажется, что ты не двигался.
- Чем выше ловкость и телесная сила, тем дольше висишь на блоке: у новичка около 2,5 секунды, на пределе втрое дольше. Телесная сила — новый скрытый навык, растёт от ближнего боя, ран и виса.
- Рассеянный или выдохшийся туман рвётся на клочья, они разлетаются в стороны.
- Огненный шар, выдохнутый в туман, выжигает часть оставшегося ему времени.
- Чакру в ногах, кулаке и туловище чуют издалека. С чакрой в своих глазах видно, какие именно части тела зарядил противник.
- С чакрой в глазах чакра противника видна и сквозь стены, тусклее, чем на виду. Тот, у кого ничего не заряжено, едва брезжит, и только вблизи.
- Рывок с ударом и заход за спину (рывок или Шуншин с S) теперь требуют чакры в глазах и тратят её. Без неё цель не подсвечивается. Рывок, который ставит перед врагом, работает и так.
- Держишь клавишу чакры и добавляешь левый Alt — чакра идёт сразу и в ноги, и в глаза.
- С метки Чунина в контроле колесо мыши при зажатой клавише чакры меняет, сколько её уходит на одно движение: больше — прыжок и рывок сильнее и быстрее, меньше — чакры хватит надолго. Размах растёт с контролем.
- Кунай: новый вид и настоящая объёмная модель, у Куная Кирико тоже.
- Зажал ПКМ с кунаем — встаёшь в защитную стойку; при броске рука прижимает его к себе и резко разгибается.
- Брошенные кунаи торчат из блоков под разными углами.
- Оружие и инструменты в зубах держатся за рукоять, а кунай — ребром.
- Телесная сила теперь бьёт: до двойного урона вблизи, второй ряд сердец и на 15% меньше получаемого урона. Всё растёт постепенно.
- Утяжелители для ног: надеваются вместо штанов, делаются из кожи и железа. Замедляют всегда, зато до Генина ловкость и скорость растут в них в полтора раза быстрее; к Чунину прибавка сходит на нет.
- Медитировать можно сидя на воде. В горах и редких биомах медитация работает на 20% лучше.
- В медитации, опустив взгляд, видишь и своё туловище, а ноги стали ближе.
- С чакрой в груди гораздо дольше хватает дыхания под водой, она при этом понемногу уходит.
- Заряженный чакрой кунай летит быстрее и от скорости бьёт сильнее.
- На большой скорости за тобой летит пыль, а по воде — брызги, если не тормозишь Shift.
- Сохранять скорость в прыжках на чакре теперь надо уметь: новичок теряет её весь прыжок, Генин — только в падении, Чунин уже не теряет.
- Отскок от стены или с зацепа, когда над тобой блок, больше не бьёт головой: вылетаешь из-под него с полной скоростью.
- Прыжок и рывок вверх вплотную к стене идут вдоль неё, а углы блоков больше не цепляют голову.
- По стенам можно переходить и на соседние блоки, через внутренние и наружные углы.
- Бежишь вверх по стене и жмёшь прыжок — рывок дальше вверх, не отрываясь от неё.
- Операторам: `/chakrajutsu level` задаёт уровни умений, все сразу или по одному, словом или числом.
- 0.7.4 нужна и серверу, и всем игрокам: со старыми версиями она не соединяется.

## 0.7.3-alpha

**EN**
- You can no longer bounce around an enemy forever: a flying strike adds no speed, and the rebound off an enemy keeps 80% of it. Rebounds off the ground and walls still keep 95%.
- Legs fill three times slower in the air than on the ground, water or a wall.
- A strike that kills gives no rebound: you keep flying past on your momentum.
- Legs take twice as long to fill.
- An unrolled scroll must stay in your hotbar: put it away or drop it and the training stops.
- Kunai: LMB is a quick stab, tapping RMB deflects incoming kunai, arrows and snowballs, holding and releasing RMB throws it.
- A thrown kunai flies straight through enemies and sticks in the first block. Right-click it with an empty hand to take it back.
- Kiriko's Kunai: the same kunai with its own look, crafted from a kunai and purple dye.
- New hidden skill, Speed: it grows from chakra running, rhythm rebounds (longer streaks give more) and Body Flicker. A beginner moves at half the speed and distance, a Jonin as everyone did before, a Sannin 10% faster. In old worlds it starts at your agility.
- Chained chakra jumps speed up in flight: 110% by the end of the first, 120% by the end of the second and so on. Falling no longer eats your speed while you hold a direction.
- An R dash in the air below the horizon is 10% faster on top of that, for two portions of chakra.
- With chakra in your legs you walk on powder snow and even lava. Lava drains chakra twice as fast and sets you on fire; Fire Resistance helps.
- Clones hold what you hold and swap items with you.
- Wall walking no longer throws you over the block: at an edge you walk on to its next side, from wall to top, over to the opposite wall, underneath or around the corner. The camera turns only as much as the surface does and never ends up facing back.
- You see your crossed legs when you look down in lotus meditation.
- No more sparks in the shield aura.
- Mist is a solid white dome from the outside. Inside it, the shield aura and chakra in a fist or legs shine through, and anyone gathering chakra shows as a silhouette to everyone.
- After death both energies come back full.
- Grabbing a block with Shift presses you tight against it, including fences, trunks and slabs.
- Each R dash in a row in the air has its own animation, from the first to the fifth.
- Clan menu (K), a first draft: create a clan, invite players, see who is in it. Your clan's chakra no longer scares or presses you, it shows as white strokes instead of black.
- Fear also reddens the edges of the screen, like the world border.
- In someone else's mist you cannot get behind an enemy or dash at them with a strike. Only the one who made the mist can.
- Charge any weapon with the hand chakra seal: a sword, an axe, a kunai before throwing, a trident, a bow or a crossbow. The chakra leaves with the hit or the shot, and others sense you charging.
- Left Alt + R sends chakra into your eyes: you sense chakra up to twice as far and the strokes gather on the side it comes from.
- Hanging on a block and looking away from it, you let go with one hand and turn your body that way.
- Both the server and all players need 0.7.3; it does not connect to older versions.

**RU**
- Скакать вокруг врага без конца больше нельзя: удар с налёта не прибавляет скорости, а отскок от врага сохраняет 80%. От земли и стен по-прежнему 95%.
- В воздухе ноги заряжаются втрое медленнее, чем на земле, воде или стене.
- Удар, который убил, не даёт отскока: летишь дальше по инерции.
- Ноги заряжаются вдвое дольше.
- Развёрнутый свиток должен лежать в хотбаре: убрал или выкинул — обучение прерывается.
- Кунай: ЛКМ — быстрый удар, короткое ПКМ отбивает летящие кунаи, стрелы и снежки, подержать и отпустить ПКМ — бросок.
- Брошенный кунай пролетает врагов насквозь и втыкается в первый блок. Забрать его — ПКМ пустой рукой.
- Кунай Кирико: тот же кунай с другим видом, крафт — кунай и фиолетовый краситель.
- Новое скрытое умение — скорость: растёт от бега на чакре, отскоков в темпе (длинная серия даёт больше) и Шуншина. У новичка скорость и дальность вдвое меньше, у Джонина — как раньше у всех, у Санина на 10% больше. В старых мирах начинается с твоей ловкости.
- Прыжки на чакре подряд разгоняют прямо в полёте: к концу первого 110%, второго 120% и так далее. Пока держишь направление, падение скорость не съедает.
- Рывок R в воздухе, глядя ниже горизонта, ещё на 10% быстрее, но стоит двух порций чакры.
- С чакрой в ногах можно ходить по рыхлому снегу и даже по лаве. На лаве чакра уходит вдвое быстрее, и ты горишь; спасает огнестойкость.
- Клоны держат в руках то же, что и ты, и меняют предмет вместе с тобой.
- Ходьба по стене больше не перебрасывает через блок: у края идёшь дальше по следующей грани — со стены на верх, на противоположную стену, под блок или за угол. Камера поворачивается ровно на угол между гранями, а не назад.
- В медитации, опустив взгляд, видишь свои скрещённые ноги.
- В ауре щита больше нет молний.
- Снаружи туман — глухой белый купол. Внутри сквозь пелену видны покров щита и чакра в кулаке и ногах, а силуэт того, кто копит чакру, видят все.
- После смерти обе энергии полные.
- Зацеп на Shift прижимает вплотную к блоку, в том числе к забору, стволу и плите.
- У каждого рывка R подряд в воздухе своя анимация, от первого до пятого.
- Меню клана (K), пока черновое: создать клан, позвать игроков, увидеть, кто в нём. Чакра своих больше не пугает и не давит, её видно белыми полосками вместо чёрных.
- От ужаса края экрана ещё и краснеют, как у границы мира.
- В чужом тумане нельзя зайти врагу за спину и рвануть к нему с ударом. Это может только хозяин тумана.
- Печатью чакры в руке заряжается любое оружие: меч, топор, кунай перед броском, трезубец, лук и арбалет. Чакра уходит с ударом или выстрелом, а то, как ты её копишь, чувствуют другие.
- Левый Alt + R — чакра в глаза: чужую чакру чуешь до двух раз дальше, а штрихи собираются с той стороны, откуда она давит.
- Висишь на блоке и смотришь от него — персонаж отпускает одну руку и поворачивается туда боком.
- 0.7.3 нужна и серверу, и всем игрокам: со старыми версиями она не соединяется.

## 0.7.2-alpha

**EN**
- Legs hold ten times more chakra and fill only 10% longer. Charge them before a fight and spend them bit by bit.
- A dash, chakra jump, wall jump or Body Flicker takes one portion instead of everything in the legs: a full charge lasts for about ten moves. Their strength depends on chakra control, not on how full the legs are; only the last move on the leftovers is weaker.
- Chakra for the legs costs half as much: a full charge takes about half of a beginner's reserve.
- Shield aura: while your torso is charged, blue-white flames of chakra rise off your body with rare sparks, like the Raikage's cloak. The more chakra in the shield, the thicker and taller they are. Everyone sees it; in first person there is only a faint glow at the edges.
- Clones copy the look of your chakra too: the shield aura, charging sparks, the glowing palm, the fireball, the gust and the lightning. It is only an image: no damage, no fire, and nobody senses chakra in them.
- Both the server and all players need 0.7.2; it does not connect to older versions.

**RU**
- В ноги помещается в 10 раз больше чакры, а заряжаются они лишь на 10% дольше. Заряди их перед боем и трать понемногу.
- Рывок, прыжок на чакре, отскок от стены и Шуншин берут одну порцию, а не всё, что есть в ногах: полных ног хватает примерно на 10 движений. Их сила зависит от контроля, а не от наполнения; слабее выходит только последнее, на остатке.
- Чакра в ноги вдвое дешевле: полный заряд стоит новичку около половины запаса.
- Аура щита: пока туловище заряжено, от тела поднимаются сине-белые языки чакры с редкими искрами, как у Райкаге. Чем больше чакры в щите, тем они гуще и выше. Видят все, от первого лица — только слабый отсвет по краям.
- Клоны повторяют и вид твоей чакры: ауру щита, искры заряда, свечение ладони, огненный шар, порыв ветра и молнию. Это только картинка: они не ранят, не поджигают, и чакры в них никто не чувствует.
- 0.7.2 нужна и серверу, и всем игрокам: со старыми версиями она не соединяется.

## 0.7.1-alpha

**EN**
- S walks backwards again after a dash behind an enemy.
- The concentration seal and lotus meditation heal you, faster with practice. Body energy is capped by health: half health means half body energy.
- Abilities grow smoothly with practice; ranks are only marks on the scale. Body Flicker without seals starts at a couple of blocks, jumping onto a target misses until you practise, you hold on to a ledge longer with agility, and Lightning Strike can be tried early but slips often.
- Water and walls: below Genin control you need the concentration seal. After that you can go without it, but chakra drains faster; by Jonin it costs the same.
- Body Flicker by double tap uses chakra stored in the legs; double-tap Space to go up. Until you can do it, a double tap quickly charges the legs.
- Dashes by releasing R in the air are limited until you land: none for a beginner, up to five with agility, shown as dots under the crosshair. You push off a puff of smoke.
- Momentum: above 120% of rhythm speed landing no longer stops you. Stop with a downward R dash (hurts without chakra in the legs), with Shift and chakra in the legs, or against a wall: bounce off it or take damage.
- The pause before a rhythm bounce happens only next to the ground or wall. Legs keep running in rhythm.
- Stepping off a wall onto a block turns the camera by exactly 90 degrees.
- Clones distract: they circle your enemy, fake swings, lure mobs away and copy your seals, but there is no chakra in them.
- Cinematic bars in chakra jumps and dashes. Meditation texts moved to the right edge of the screen.
- The technique key is now Mouse 5. If you played 0.7.0, change it in the controls yourself.
- Both the server and all players need 0.7.1; it does not connect to 0.7.0.

**RU**
- S снова ведёт назад после рывка за спину врага.
- Печать концентрации и медитация в лотосе лечат, с опытом быстрее. Телесная энергия зависит от здоровья: половина здоровья — половина энергии.
- Умения крепнут с практикой плавно, ранги — только метки на шкале. Шуншин без печатей начинается с пары блоков, прыжок на цель сперва с промахом, на краю блока с ловкостью держишься дольше, Удар молнии можно пробовать рано, но он часто срывается.
- Вода и стены: до Генина в контроле нужна печать концентрации. Дальше можно и без неё, но чакра уходит быстрее, а к Джонину — уже так же.
- Шуншин двойным нажатием тратит чакру из ног; двойной пробел — вверх. Пока он не даётся, двойное нажатие быстро заряжает ноги.
- Рывки отпусканием R в воздухе ограничены до приземления: у новичка ни одного, с ловкостью до пяти, остаток — точки под прицелом. Отталкиваешься от облачка дыма.
- Инерция: быстрее 120% скорости темпа приземление не останавливает. Встать можно рывком R вниз (без чакры в ногах — с уроном), Shift с чакрой в ногах или о стену: оттолкнись или получишь урон.
- Пауза перед отскоком в темпе — только у самой земли или стены. Ноги в темпе бегут.
- Выходишь со стены на верх блока — камера поворачивается ровно на 90°.
- Клоны отвлекают: кружат вокруг врага, замахиваются, сманивают мобов и повторяют твои печати, но чакры в них нет.
- Киношные полосы в прыжках и рывках на чакре. Надписи в медитации — у правого края экрана.
- Чакра в технику — кнопка мыши 5. Если играл в 0.7.0, поменяй её в настройках управления сам.
- 0.7.1 нужна и серверу, и всем игрокам: с 0.7.0 она не соединяется.

## 0.7.0-alpha

**EN**
- Two chakra keys: R charges the body (legs), Mouse 4 feeds the sealed technique. Both can be rebound; the same key for both works too.
- Defence: hold Shift while charging and chakra fills the torso instead of the arms. A charged torso absorbs up to 80% of each hit until it runs out; the body diagram shows it.
- An enemy within dash range is outlined when your legs hold chakra: LMB dashes to them and strikes. In rhythm the flying strike is still free, grows with speed and bounces you off.
- Chakra dashes put you right in front of the enemy you aim at, or behind them while S is held.
- Body Flicker without seals from Jonin rank: double-tap W/A/S/D.
- Body animations for chakra movement, visible to other players; while moving on chakra the held item goes between the teeth.
- Vision narrows with speed; fear from a much stronger player brings warden darkness and a heartbeat.
- Seal wheel: LMB held before opening forms the hand seal, and the wheel does not reopen until V is released.
- Without chakra, running, jumping and falling are fully vanilla at any agility.
- Third-person camera no longer enters blocks while you walk on walls; smoother landing on water.
- Both the server and all players need this version. Worlds from 0.6.0 open as before.

**RU**
- Две клавиши чакры: R копит её в теле (ноги), кнопка мыши 4 вливает в сложенную технику. Обе меняются в настройках, можно поставить и одну на всё.
- Защита: с зажатым Shift чакра заполняет туловище, а не руки. Заряженное туловище гасит до 80% каждого удара, пока чакра не кончится; видно на схеме тела.
- Если в ногах есть чакра и враг в дальности рывка, он подсвечен контуром: ЛКМ — рывок к нему с ударом. В темпе удар с налёта по-прежнему бесплатный, растёт со скоростью и отбрасывает тебя от врага.
- Рывок на чакре ставит прямо перед врагом под прицелом, с зажатой S — у него за спиной.
- Шуншин без печатей с ранга Джонина: двойное нажатие W/A/S/D.
- Анимации тела для движений на чакре, видны и другим игрокам; в таком движении предмет из руки — в зубах.
- Зрение сужается от скорости; страх перед намного более сильным игроком — темнота, как от вардена, и стук сердца.
- Колесо печатей: ЛКМ, зажатая ещё до колеса, складывает печать в руке, а само колесо не открывается снова, пока не отпустишь V.
- Без чакры бег, прыжок и падение полностью ванильные при любой ловкости.
- Камера от третьего лица на стене больше не заходит в блоки; на воду встаёшь плавнее.
- Версия нужна одинаковая у сервера и всех игроков. Миры с 0.6.0 открываются как раньше.

## 0.6.0-alpha — first public alpha

**EN**
- First public test build for Minecraft 1.21.1 / NeoForge 21.1.
- Round hand seal wheel (V) with gradient, 12 seals, seal names shown in third person, per-seal speed growth, seals visible to other players, item held in teeth.
- Chakra: yin-yang orb (spiritual/physical), body diagram, weakness and fainting, overdraw from body energy, chakra capacity growth up to 800.
- Hidden chakra control and agility, word-only ranks Academy → Sannin, Shinobi Journal, meditation in lotus pose.
- Scroll training with misfires; 7 techniques: Body Flicker, Clone, Hidden Mist, Fireball, Great Breakthrough, Earth Wall, Lightning Strike.
- Mobility: chakra jumps and dashes, momentum that builds from chained jumps and dashes, downward dash, jump/dash to a target you look at, water walking, wall and ceiling walking (gravity shift, Ctrl on a wall), rhythmic wall kicks, wall grab from above and below (Shift) and ledge climb, ninja run, fall damping, chakra shield.
- Rhythm back-flip (LMB): hit the timing to keep 95% of your speed; arrow hints show the window.
- Chakra in hand (LMB in wheel) for a strong punch.
- Sensing: tension strokes and fear paralysis from much stronger players.
- Server game rules and operator commands.

**RU**
- Первая публичная тестовая сборка для Minecraft 1.21.1 / NeoForge 21.1.
- Круглое колесо печатей (V) с градиентом, 12 печатей, подписи печатей от третьего лица, рост скорости каждой печати, печати видны другим игрокам, предмет в зубах.
- Чакра: шар инь-ян (духовная/телесная), схема тела, слабость и обморок, излишек из телесной энергии, рост объёма до 800.
- Скрытые контроль чакры и ловкость, ранги словами Академия → Санин, «Дневник шиноби», медитация в позе лотоса.
- Обучение по свиткам с осечками; 7 техник: Шуншин, Клонирование, Туман, Огненный шар, Порыв ветра, Земляная стена, Удар молнии.
- Мобильность: прыжки и рывки на чакре, разгон от цепочки прыжков и рывков, рывок вниз, прыжок и рывок к цели по взгляду, ходьба по воде, стенам и потолку (смена гравитации, Ctrl на стене), отскоки от стен в ритме, зацеп Shift сверху и снизу, подъём на уступ, бег ниндзя, смягчение падения, щит.
- Отскок в ритме (ЛКМ): попал в темп — сохраняешь 95% скорости, стрелки подсказывают момент.
- Чакра в руке (ЛКМ в колесе) для сильного удара.
- Чувство силы: штрихи напряжения и паралич страхом от намного более сильных игроков.
- Правила игры для серверов и команды оператора.

Known issues / Известные проблемы: no seal icons yet, no Substitution/Transformation, no elements or kekkei genkai; balance is rough. / Нет иконок печатей, Подмены и Превращения, стихий и геномов; баланс сырой.
