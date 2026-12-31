package io.github.abecedapo.tabiji.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.abecedapo.tabiji.anki.AnkiAccess
import io.github.abecedapo.tabiji.anki.AnkiReport
import io.github.abecedapo.tabiji.anki.AnkiSource
import io.github.abecedapo.tabiji.art.Actor
import io.github.abecedapo.tabiji.art.ArtLibrary
import io.github.abecedapo.tabiji.art.Drawing
import io.github.abecedapo.tabiji.art.LocalArt
import io.github.abecedapo.tabiji.art.Picture
import io.github.abecedapo.tabiji.art.PlacePicture
import io.github.abecedapo.tabiji.art.figure
import io.github.abecedapo.tabiji.game.Controller
import io.github.abecedapo.tabiji.game.GameState
import io.github.abecedapo.tabiji.game.NoVoice
import io.github.abecedapo.tabiji.game.NoSounds
import io.github.abecedapo.tabiji.game.Screen
import io.github.abecedapo.tabiji.game.Sound
import io.github.abecedapo.tabiji.game.Sounds
import io.github.abecedapo.tabiji.game.UpdateState
import io.github.abecedapo.tabiji.game.Updates
import io.github.abecedapo.tabiji.game.Voice
import io.github.abecedapo.tabiji.game.heard
import io.github.abecedapo.tabiji.session.Trouble
import io.github.abecedapo.tabiji.world.Reading
import io.github.abecedapo.tabiji.world.appearance
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** For one practice fight, for travelling together, or the ID that finds a player. */
enum class Invitation { FIGHT, TRAVEL, ID }

/** What differs between a phone and a computer. */
interface Platform {
    val version: String

    /** Only builds for testing say so. */
    val edition: String get() = if (version.endsWith("-test") || version.endsWith("-debug")) "Test version ${version.substringBefore('-')}" else "Version $version"
    val anki: AnkiSource

    /** Reads Japanese aloud, if this device can. */
    val voice: Voice get() = NoVoice

    /** Asks for access to Anki. [onAnswer] runs whatever the answer is. */
    fun requestAnki(onAnswer: () -> Unit)

    val sounds: Sounds get() = NoSounds

    /** Brings new versions, if this one can replace itself. */
    val updates: Updates? get() = null

    val shareLabel: String

    /** Sends a code to somebody, with a few words about [what] it is good for. */
    fun share(code: String, what: Invitation)

    /** Whether to show the number key that chooses each action. */
    val showsKeys: Boolean get() = false

    /** Calls [onBack] for the back gesture on a phone. A computer uses the Escape key instead. */
    @Composable
    fun Back(enabled: Boolean, onBack: () -> Unit)
}

@Composable
fun TabijiScreens(
    state: GameState,
    controller: Controller,
    art: ArtLibrary,
    platform: Platform,
) {
    val teacher = controller.desk.teacher
    val help = state.hero?.reading != Reading.KANA
    val sounds = remember(help, state.study.lessons) { { kana: String -> help && !teacher.canRead(state.study, kana) } }
    val speaks by platform.voice.state.collectAsState()
    LaunchedEffect(speaks) { controller.desk.voice(speaks) }
    val play = remember(platform) { { sound: Sound -> controller.state.value.volume.let { if (it > 0) platform.sounds.play(sound, it / 100f) } } }
    LaunchedEffect(controller, platform) {
        var before = controller.state.value
        controller.state.collect { now -> heard(before, now).forEach(play); before = now }
    }
    CompositionLocalProvider(LocalVoice provides platform.voice, LocalArt provides art, LocalContent provides controller.world.content, LocalSounds provides sounds, LocalPlay provides play) {
        platform.Back(state.canGoBack, controller::back)
        // The first screen lets its picture reach behind the status bar.
        val sides = if (state.screen == Screen.TITLE) WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom) else WindowInsets.safeDrawing
        Column(Modifier.fillMaxSize().background(LocalColours.current.background).windowInsetsPadding(sides)) {
            if (state.unsaved) Unsaved(controller)
            platform.updates?.let { NewVersion(it, state) }
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) { Current(state, controller, platform) }
        }
    }
}

/** A new version has arrived. It never interrupts a fight or an exam. */
@Composable
private fun NewVersion(updates: Updates, state: GameState) {
    val now by updates.state.collectAsState()
    var later by rememberSaveable { mutableStateOf(false) }
    if (now.state != UpdateState.READY || later || state.screen !in listOf(Screen.TITLE, Screen.WORLD, Screen.JOURNAL, Screen.LEARN, Screen.BAG, Screen.HERO, Screen.MORE)) return
    val c = LocalColours.current
    Row(Modifier.fillMaxWidth().background(c.surface).padding(horizontal = Space.wide, vertical = Space.small), Arrangement.spacedBy(Space.small), Alignment.CenterVertically) {
        Label("Version ${now.version} is ready. It begins with the next start.", Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }, Type.small)
        Action("Later", { later = true })
        Action("Restart now", updates::restartNow, emphasis = Emphasis.MAIN)
    }
}

/** The device is full. The game goes on, but the player has to know. */
@Composable
private fun Unsaved(controller: Controller) = Row(
    Modifier.fillMaxWidth().background(LocalColours.current.surface).padding(horizontal = Space.wide, vertical = Space.small),
    Arrangement.spacedBy(Space.normal), Alignment.CenterVertically,
) {
    Label("This device has no room left, so your last steps are not saved yet. Free some space before you close the game.", Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Assertive }, Type.small, LocalColours.current.warning)
    Action("Try again", controller::saveAgain)
}

@Composable
private fun Current(state: GameState, controller: Controller, platform: Platform) {
    val fight = remember(controller) { FightActions(platform.showsKeys, controller) }
    when {
        state.screen == Screen.FIGHT -> state.fightView(controller.world.content)?.let {
            FightScreen(it, fight)
        }
        state.conflict != null -> ConflictScreen(state, controller)
        state.screen == Screen.TITLE -> Title(state, controller, platform)
        state.screen == Screen.CREATE -> Create(state, controller)
        state.screen == Screen.CLAIM -> Claim(state, controller)
        state.screen == Screen.CHECK && state.check != null -> CheckScreen(state, controller, platform.showsKeys)
        state.screen == Screen.DARE && state.dare != null -> DareScreen(state, controller, platform.showsKeys)
        state.screen == Screen.RESTYLE -> RestyleScreen(state, controller)
        state.screen == Screen.LESSON -> LessonScreen(state, controller, platform.showsKeys)
        state.screen == Screen.PUZZLE -> PuzzleScreen(state, controller, platform.showsKeys)
        state.screen == Screen.HAUL -> HaulScreen(state, controller, platform.showsKeys)
        state.screen == Screen.DELVE -> DelveScreen(state, controller, platform.showsKeys, fight)
        state.screen == Screen.CHAT -> ChatScreen(state, controller)
        state.screen == Screen.DUEL && state.duel != null -> DuelScreen(state, controller, platform.showsKeys)
        state.screen == Screen.JOIN -> Join(state, controller)
        state.screen == Screen.LOBBY -> Lobby(state, controller, platform)
        state.screen == Screen.DRAWINGS -> Drawings(controller::back)
        else -> Frame(state, controller) { wide ->
            when (state.screen) {
                Screen.LEARN -> JournalScreen(state, controller, notebook = true)
                Screen.DARES -> DaresScreen(state, controller)
                Screen.LESSONS -> LessonsScreen(state, controller)
                Screen.PRACTICE -> PracticeScreen(state, controller, platform.anki.appName)
                Screen.CHART -> ChartScreen(state, controller, wide)
                Screen.RESULT -> ResultScreen(state, controller)
                Screen.KNOWN -> KnownScreen(state, controller)
                Screen.PAGES -> PagesScreen(state, controller)
                Screen.CARDS -> CardsScreen(state, controller, platform)
                Screen.MAP -> MapScreen(state, controller)
                Screen.FISHING -> FishingScreen(state, controller, platform.showsKeys)
                Screen.GATHERING -> GatheringScreen(state, controller, platform.showsKeys)
                Screen.WORKSHOP -> WorkshopScreen(state, controller, wide)
                Screen.DIGGING -> DiggingScreen(state, controller, platform.showsKeys)
                Screen.TRACKING -> TrackingScreen(state, controller, platform.showsKeys)
                Screen.KITCHEN -> KitchenScreen(state, controller, platform.showsKeys)
                Screen.KETTLE -> KettleScreen(state, controller, platform.showsKeys)
                Screen.ORDERS -> OrdersScreen(state, controller)
                Screen.BOOK -> BookScreen(state, controller)
                Screen.HOUSE -> HouseScreen(state, controller, wide)
                Screen.MUSEUM -> MuseumScreen(state, controller)
                Screen.PETS -> PetsScreen(state, controller, wide)
                Screen.TAMING -> TamingScreen(state, controller, platform.showsKeys)
                Screen.SHOP -> ShopScreen(state, controller, wide)
                Screen.JOURNAL -> JournalScreen(state, controller, notebook = false)
                Screen.BAG -> BagScreen(state, controller, wide)
                Screen.HERO -> HeroScreen(state, controller, wide)
                Screen.FRIEND -> FriendScreen(state, controller, platform)
                Screen.FRIENDS -> FriendsScreen(state, controller, wide)
                Screen.PEOPLE -> PeopleScreen(state, controller, platform)
                Screen.PERSON -> PersonScreen(state, controller, wide)
                Screen.VISIT -> VisitScreen(state, controller)
                Screen.TRADE -> TradeScreen(state, controller, wide)
                Screen.PARTY -> PartyScreen(state, controller, wide)
                Screen.ME -> MeScreen(state, controller, wide)
                Screen.CONTESTS -> ContestsScreen(state, controller, wide)
                Screen.CONTEST -> ContestScreen(state, controller, platform.showsKeys)
                Screen.DUELS -> DuelsScreen(state, controller, wide)
                Screen.FEATS -> FeatsScreen(state, controller, wide)
                Screen.MORE -> More(state, controller, platform)
                Screen.POINTS -> Points(state, controller)
                Screen.DEVICE -> DeviceCode(state, controller)
                else -> WorldScreen(state, controller, platform, wide)
            }
        }
    }
}

/** One fight with a code, without a lasting friendship. */
@Composable
private fun Join(state: GameState, controller: Controller) = Page("Practise with a code", controller::back) {
    var code by rememberSaveable { mutableStateOf("") }
    Label("One fight at standard strength. To travel together, use the page of your friends instead.", colour = LocalColours.current.quiet)
    Action(if (state.busy) "Connecting" else "Make a code", controller::invite, Modifier.fillMaxWidth(), Emphasis.MAIN, enabled = !state.busy)
    Label("Or enter the code you got", Modifier.padding(top = Space.small), Type.strong)
    CodeField(code, 6, "Code for the fight") { code = it }
    Problem(state)
    Action(if (state.busy) "Connecting" else "Join the fight", { controller.join(code) }, Modifier.fillMaxWidth(), enabled = code.length == 6 && !state.busy)
}

/** Waiting for the other player. A friend sees the call by themselves, anyone else needs the code. */
@Composable
private fun Lobby(state: GameState, controller: Controller, platform: Platform) = Page(if (state.counts) "Waiting for ${state.hero?.friend?.name ?: "your friend"}" else "Invite to a fight", controller::back) {
    val c = LocalColours.current
    val table = state.table ?: return@Page
    val puzzle = state.puzzle?.puzzle
    val art = LocalArt.current
    val content = LocalContent.current
    val me = state.hero?.appearance?.let { remember(art, it) { art.figure(it, content) } }
    PlacePicture(
        when {
            puzzle != null -> controller.world.content.puzzles.getValue(puzzle.id).first
            state.haul != null -> controller.world.content.masters.getValue(state.haul.master.id).first
            state.delve != null -> controller.world.content.let { c -> c.place(c.cave(state.delve.id).place) }
            else -> controller.world.content.foes.getValue(state.foe).first
        }.scene, null, Modifier.fillMaxWidth().height(200.dp).clip(Shapes.button), top = 60f, dim = c.dark, light = state.now.part.light,
        actors = { listOf(Actor("hero.swordbearer", it.centre - 110f, 404f, 1.5f, lean = -16f, figure = me), Actor("campfire", it.centre + 70f, 410f, 1.2f, contact = 0.8f)) },
    )
    if (!state.counts) Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Label("Your code", style = Type.small, colour = c.quiet)
        Label(table.info.code, style = Type.code)
    }
    when (table.trouble) {
        Trouble.RECONNECTING -> Label("No connection. Still trying.", Modifier.fillMaxWidth(), Type.small, c.warning, TextAlign.Center)
        Trouble.GONE -> Label("This invitation has expired. Make a new one.", Modifier.fillMaxWidth(), Type.small, c.error, TextAlign.Center)
        else -> Label(
            if (state.counts) "Their game shows that you are here. It starts as soon as they come." else "The fight starts when your friend enters the code.",
            Modifier.fillMaxWidth(), Type.small, c.quiet, TextAlign.Center,
        )
    }
    // The friend may be waiting somewhere else at the same time.
    if (state.friend.letter?.callsTo != null) FriendCalls(state, controller)
    if (puzzle != null) { if (controller.canRead(puzzle)) Action("Read it alone instead", { controller.cancelWaiting(); controller.solveAlone() }, Modifier.fillMaxWidth(), Emphasis.MAIN) }
    else if (state.haul != null) Action("Try it alone instead", { controller.cancelWaiting(); controller.haulAlone() }, Modifier.fillMaxWidth(), Emphasis.MAIN)
    else if (state.delve != null) state.delve.id.let { id -> Action("Go down alone instead", { controller.cancelWaiting(); controller.delveAlone(id) }, Modifier.fillMaxWidth(), Emphasis.MAIN) }
    else if (state.counts) Action("Fight alone instead", { controller.cancelWaiting(); controller.fightAlone() }, Modifier.fillMaxWidth(), Emphasis.MAIN)
    else Action(platform.shareLabel, { platform.share(table.info.code, Invitation.FIGHT) }, Modifier.fillMaxWidth(), Emphasis.MAIN)
    Action("Stop waiting", controller::cancelWaiting, Modifier.fillMaxWidth())
}

private val Kinds = listOf("creatures" to "Creatures", "fish" to "Fish", "people" to "People", "weapons" to "Weapons", "armour" to "Armour", "items" to "Items", "resources" to "Materials", "buildings" to "Buildings", "environment" to "Nature and objects")
private val PlaceNames = mapOf("riverside" to "Riverside", "square" to "Village square", "forge" to "Forge", "market" to "Market corner", "riverbank" to "Riverbank", "edge" to "Forest edge", "trail" to "Old trail", "greenwood" to "Clearing", "hollow" to "Hollow oak", "school" to "Schoolhouse", "lake" to "Mirror Lake", "reeds" to "In the reeds", "island" to "Lantern Island", "mill" to "Old mill", "pond" to "Mill pond", "inn" to "Inn kitchen", "slope" to "Cedar slope", "minehead" to "Old mine", "gallery" to "Upper gallery", "gallery.camp" to "Camp in the mine", "hall" to "Hall of the guardian", "ironhold" to "Ironhold", "sakura" to "Sakura Valley", "ruins" to "Forgotten Ruins",
    "harbour" to "Whale Harbour", "lanterns" to "Lantern workshop", "beach" to "Long beach", "rocks" to "Outer rocks", "lighthouse" to "Old lighthouse", "shore.sea" to "At the sea", "open.sea" to "Far out", "causeway" to "Tide causeway", "forum" to "Sunken square", "halls" to "The sunken halls", "halls.camp" to "A dry step", "throne" to "Hall of the regent", "steps" to "Thousand steps", "temple" to "Cloud temple", "kettle" to "Kettle house", "ashgate" to "Ash gate", "ashfield" to "Ash plain", "spring" to "Red spring", "crater" to "The old fire")

/** Everything that is drawn so far, at the size of the game. */
@Composable
private fun Drawings(onBack: () -> Unit) = Column(Modifier.widthIn(max = 1100.dp).fillMaxSize()) {
    val c = LocalColours.current
    val library = LocalArt.current
    TopLine("Drawings", onBack) { Label("${library.all.size} so far", style = Type.small, colour = c.quiet) }
    LazyVerticalGrid(
        GridCells.Adaptive(104.dp), Modifier.weight(1f).padding(horizontal = Space.wide),
        horizontalArrangement = Arrangement.spacedBy(Space.small), verticalArrangement = Arrangement.spacedBy(Space.small),
    ) {
        library.allPlaces.forEach { place ->
            item(place.id, { GridItemSpan(if (maxLineSpan >= 8) maxLineSpan / 2 else maxLineSpan) }) {
                Box(Modifier.fillMaxWidth().height(180.dp).clip(Shapes.field)) {
                    PlacePicture(place.id, PlaceNames[place.id] ?: place.id, Modifier.fillMaxSize(), top = 40f, dim = c.dark)
                    Label(PlaceNames[place.id] ?: place.id, Modifier.padding(Space.small).clip(Shapes.bar).background(c.background).padding(horizontal = Space.small, vertical = 2.dp), Type.smallStrong)
                }
            }
        }
        Kinds.forEach { (kind, title) ->
            item(kind, { GridItemSpan(maxLineSpan) }) { Label(title, Modifier.padding(top = Space.normal), Type.heading) }
            items(library.all.filter { it.kind == kind }, { it.id }) { Tile(it) }
        }
        item("end", { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.size(Space.wide)) }
    }
}

@Composable
private fun Tile(drawing: Drawing) {
    val c = LocalColours.current
    val versions = listOf<String?>(null) + LocalArt.current.variantsOf(drawing.id)
    var at by rememberSaveable(drawing.id) { mutableIntStateOf(0) }
    val more = versions.size > 1
    Column(Modifier.clip(Shapes.field).clickable(enabled = more, role = Role.Button, onClickLabel = "Next colours") { at = (at + 1) % versions.size }, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().height(96.dp).clip(Shapes.field).background(c.field), Alignment.Center) {
            Picture(drawing.id, drawing.name, Modifier.fillMaxSize().padding(if (drawing.width <= 64) 14.dp else 6.dp), versions[at])
        }
        Label(drawing.name, Modifier.padding(top = Space.tiny), Type.small, align = TextAlign.Center, maxLines = 2)
        if (more) Label("${at + 1} of ${versions.size}", style = Type.small, colour = c.quiet)
    }
}
