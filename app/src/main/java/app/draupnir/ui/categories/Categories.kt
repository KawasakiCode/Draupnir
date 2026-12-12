package app.draupnir.ui.categories

import android.icu.text.BreakIterator
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.draupnir.data.DefaultData
import app.draupnir.data.LedgerRepository
import app.draupnir.data.db.CategoryEntity
import app.draupnir.domain.CategoryKind
import app.draupnir.ui.components.EmojiBadge
import app.draupnir.ui.design.ActionRow
import app.draupnir.ui.design.ActionStyle
import app.draupnir.ui.design.AlertAction
import app.draupnir.ui.design.AppAlert
import app.draupnir.ui.design.AppScreen
import app.draupnir.ui.design.AppTextField
import app.draupnir.ui.design.EmptyMessage
import app.draupnir.ui.design.FieldRow
import app.draupnir.ui.design.FormSheet
import app.draupnir.ui.design.GlassIconButton
import app.draupnir.ui.design.IconRowInset
import app.draupnir.ui.design.ListRow
import app.draupnir.ui.design.Section
import app.draupnir.ui.design.SectionLabel
import app.draupnir.ui.design.SegmentedControl
import app.draupnir.ui.design.ToggleRow
import app.draupnir.ui.design.pressable
import app.draupnir.ui.theme.AppShapes
import app.draupnir.ui.theme.AppTheme
import app.draupnir.ui.theme.Motion
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel

/** First user-visible character of [text], keeping multi-codepoint emoji (flags, skin tones, ZWJ) intact. */
fun firstGrapheme(text: String): String {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return ""
    val it = BreakIterator.getCharacterInstance()
    it.setText(trimmed)
    val end = it.next()
    return if (end == BreakIterator.DONE) trimmed else trimmed.substring(0, end)
}

/**
 * Create or edit a category: name, emoji and colour, with a live preview. Shared by the
 * Categories screen and the "New" chip on the transaction screen.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategoryDialog(
    initial: CategoryEntity?,
    kind: CategoryKind,
    onDismiss: () -> Unit,
    onSave: (CategoryEntity) -> Unit,
    onDelete: (() -> Unit)? = null,
    onToggleHidden: (() -> Unit)? = null,
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var emoji by remember { mutableStateOf(initial?.emoji ?: DefaultData.suggestedEmojis.first()) }
    var color by remember { mutableStateOf(initial?.color ?: DefaultData.palette.random()) }
    var customEmoji by remember { mutableStateOf("") }
    var subscription by remember { mutableStateOf(initial?.subscription ?: false) }
    val c = AppTheme.colors

    FormSheet(
        title = if (initial == null) "New Category" else "Edit Category",
        onCancel = onDismiss,
        confirmLabel = "Save",
        confirmEnabled = name.isNotBlank(),
        onConfirm = {
            onSave(
                (initial ?: CategoryEntity(name = "", kind = kind, emoji = emoji, color = color))
                    .copy(name = name.trim(), emoji = emoji, color = color, subscription = subscription),
            )
        },
    ) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            EmojiBadge(emoji, Color(color), size = 84)
            Box(Modifier.fillMaxWidth().clip(AppShapes.control).background(c.surface).padding(horizontal = 16.dp, vertical = 14.dp)) {
                AppTextField(
                    name,
                    { name = it },
                    if (kind == CategoryKind.EXPENSE) "Name, e.g. Beverages" else "Name, e.g. Salary",
                    textStyle = AppTheme.type.title3,
                    textAlign = TextAlign.Center,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        Column {
            SectionLabel("Colour")
            FlowRow(
                Modifier.fillMaxWidth().clip(AppShapes.card).background(c.surface).padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                DefaultData.palette.forEach { swatch ->
                    val selected = swatch == color
                    val ring by animateColorAsState(if (selected) c.label.copy(alpha = 0.35f) else Color.Transparent, Motion.snappy(), label = "ring")
                    Box(
                        Modifier
                            .size(40.dp)
                            .border(3.dp, ring, CircleShape)
                            .padding(5.dp)
                            .clip(CircleShape)
                            .background(Color(swatch))
                            .pressable { color = swatch },
                    )
                }
            }
        }

        Column {
            SectionLabel("Icon")
            Column(Modifier.fillMaxWidth().clip(AppShapes.card).background(c.surface).padding(10.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    DefaultData.suggestedEmojis.forEach { e ->
                        val selected = e == emoji
                        val scale by animateFloatAsState(if (selected) 1.12f else 1f, Motion.snappy(), label = "emoji")
                        Box(
                            Modifier
                                .size(44.dp)
                                .clip(AppShapes.control)
                                .background(if (selected) c.accent.copy(alpha = 0.18f) else Color.Transparent)
                                .pressable { emoji = e },
                            contentAlignment = Alignment.Center,
                        ) { Text(e, fontSize = 24.sp, modifier = Modifier.scale(scale)) }
                    }
                }
                FieldRow(label = "Other") {
                    AppTextField(
                        customEmoji,
                        {
                            customEmoji = it
                            firstGrapheme(it).takeIf { g -> g.isNotEmpty() }?.let { g -> emoji = g }
                        },
                        "Type any emoji",
                        textAlign = TextAlign.End,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        if (kind == CategoryKind.EXPENSE) {
            Section(footer = "Expenses here can repeat weekly, monthly, quarterly or yearly, and are added on their own.") {
                ToggleRow("Subscription category", subscription, { subscription = it })
            }
        }

        if (initial != null && (onToggleHidden != null || onDelete != null)) {
            Section(footer = "Hidden categories keep their history but are not offered for new transactions.") {
                onToggleHidden?.let { ActionRow(if (initial.archived) "Show Category" else "Hide Category", it) }
                onDelete?.let { ActionRow("Delete Category", it, destructive = true) }
            }
        }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class CategoriesViewModel(private val repo: LedgerRepository) : ViewModel() {
    val kind = MutableStateFlow(CategoryKind.EXPENSE)

    val categories: StateFlow<List<CategoryEntity>> = kind
        .flatMapLatest { repo.allCategories(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Category waiting for delete confirmation, with how many transactions use it. */
    var pendingDelete by mutableStateOf<Pair<CategoryEntity, Int>?>(null)
        private set

    fun save(category: CategoryEntity) = viewModelScope.launch { repo.saveCategory(category) }

    fun toggleHidden(category: CategoryEntity) =
        viewModelScope.launch { repo.saveCategory(category.copy(archived = !category.archived)) }

    fun askDelete(category: CategoryEntity) = viewModelScope.launch {
        pendingDelete = category to repo.categoryUsage(category.id)
    }

    fun cancelDelete() { pendingDelete = null }

    fun confirmDelete() = viewModelScope.launch {
        pendingDelete?.let { repo.deleteCategory(it.first.id) }
        pendingDelete = null
    }
}

@Composable
fun CategoriesScreen(onBack: () -> Unit, vm: CategoriesViewModel = koinViewModel()) {
    val kind by vm.kind.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<CategoryEntity?>(null) }
    var creating by remember { mutableStateOf(false) }
    val (visible, hidden) = categories.partition { !it.archived }

    AppScreen(
        title = "Categories",
        onBack = onBack,
        actions = { GlassIconButton(Icons.Rounded.Add, "Add category", { creating = true }) },
    ) {
        item {
            val kinds = CategoryKind.entries
            SegmentedControl(
                kinds.map { if (it == CategoryKind.EXPENSE) "Expenses" else "Income" },
                kinds.indexOf(kind),
                { vm.kind.value = kinds[it] },
            )
        }
        item {
            Section(separatorInset = IconRowInset) {
                if (visible.isEmpty()) EmptyMessage("No categories yet. Tap + to create one.")
                visible.forEach { cat -> CategoryRow(cat) { editing = cat } }
            }
        }
        if (hidden.isNotEmpty()) {
            item {
                Section(header = "Hidden", separatorInset = IconRowInset) {
                    hidden.forEach { cat -> CategoryRow(cat) { editing = cat } }
                }
            }
        }
    }

    if (creating || editing != null) {
        val current = editing
        CategoryDialog(
            initial = current,
            kind = kind,
            onDismiss = { creating = false; editing = null },
            onSave = { vm.save(it); creating = false; editing = null },
            onToggleHidden = current?.let { { vm.toggleHidden(it); editing = null } },
            onDelete = current?.let { { vm.askDelete(it); editing = null } },
        )
    }

    vm.pendingDelete?.let { (category, count) ->
        AppAlert(
            title = "Delete “${category.name}”?",
            message = buildString {
                if (count > 0) append("$count transaction${if (count == 1) "" else "s"} will be kept but become uncategorised. ")
                append("Its budget, if any, is removed. To keep its history, hide it instead.")
            },
            actions = listOf(
                AlertAction("Cancel", ActionStyle.Cancel) { vm.cancelDelete() },
                AlertAction("Delete", ActionStyle.Destructive) { vm.confirmDelete() },
            ),
        )
    }
}

@Composable
private fun CategoryRow(c: CategoryEntity, onClick: () -> Unit) {
    ListRow(
        title = c.name,
        titleColor = if (c.archived) AppTheme.colors.secondaryLabel else AppTheme.colors.label,
        leading = { EmojiBadge(c.emoji, Color(c.color), size = 34) },
        chevron = true,
        onClick = onClick,
    )
}
