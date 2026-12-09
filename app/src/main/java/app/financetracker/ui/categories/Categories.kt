package app.financetracker.ui.categories

import android.icu.text.BreakIterator
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.financetracker.data.DefaultData
import app.financetracker.data.LedgerRepository
import app.financetracker.data.db.CategoryEntity
import app.financetracker.domain.CategoryKind
import app.financetracker.ui.components.EmojiBadge
import app.financetracker.ui.components.EmptyState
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
 * Create or edit a category: name, emoji and colour. Shared by the Categories screen and the
 * "+ New" chip on the transaction screen.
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

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "New ${kind.name.lowercase()} category" else "Edit category") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    EmojiBadge(emoji, Color(color), size = 48)
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Name") },
                        placeholder = { Text("e.g. Beverages") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        modifier = Modifier.padding(start = 12.dp),
                    )
                }
                Text("Icon", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    DefaultData.suggestedEmojis.forEach { e ->
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .background(
                                    if (e == emoji) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                                    RoundedCornerShape(8.dp),
                                )
                                .clickable { emoji = e },
                            contentAlignment = Alignment.Center,
                        ) { Text(e, fontSize = 22.sp) }
                    }
                }
                OutlinedTextField(
                    value = customEmoji,
                    onValueChange = {
                        customEmoji = it
                        firstGrapheme(it).takeIf { g -> g.isNotEmpty() }?.let { g -> emoji = g }
                    },
                    label = { Text("Or type any emoji") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Colour", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DefaultData.palette.forEach { c ->
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .background(Color(c), CircleShape)
                                .then(
                                    if (c == color) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                    else Modifier,
                                )
                                .clickable { color = c },
                        )
                    }
                }
                if (initial != null && (onToggleHidden != null || onDelete != null)) {
                    Row {
                        onToggleHidden?.let {
                            TextButton(onClick = it) { Text(if (initial.archived) "Show again" else "Hide") }
                        }
                        onDelete?.let {
                            TextButton(onClick = it) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = {
                    onSave(
                        (initial ?: CategoryEntity(name = "", kind = kind, emoji = emoji, color = color))
                            .copy(name = name.trim(), emoji = emoji, color = color),
                    )
                },
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoriesScreen(onBack: () -> Unit, vm: CategoriesViewModel = koinViewModel()) {
    val kind by vm.kind.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<CategoryEntity?>(null) }
    var creating by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Categories") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { creating = true }) { Icon(Icons.Filled.Add, contentDescription = "Add category") }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            val kinds = CategoryKind.entries
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                kinds.forEachIndexed { i, k ->
                    SegmentedButton(
                        selected = kind == k,
                        onClick = { vm.kind.value = k },
                        shape = SegmentedButtonDefaults.itemShape(i, kinds.size),
                    ) { Text(if (k == CategoryKind.EXPENSE) "Expenses" else "Income") }
                }
            }
            if (categories.isEmpty()) {
                EmptyState("No categories yet. Tap + to create one.")
            }
            LazyColumn(contentPadding = PaddingValues(bottom = 88.dp)) {
                val (visible, hidden) = categories.partition { !it.archived }
                items(visible, key = { it.id }) { c -> CategoryRow(c) { editing = c } }
                if (hidden.isNotEmpty()) {
                    item {
                        Text(
                            "Hidden",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 16.dp, top = 20.dp, bottom = 4.dp),
                        )
                    }
                    items(hidden, key = { it.id }) { c -> CategoryRow(c) { editing = c } }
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
        AlertDialog(
            onDismissRequest = vm::cancelDelete,
            title = { Text("Delete “${category.name}”?") },
            text = {
                Text(
                    buildString {
                        if (count > 0) {
                            append("$count transaction${if (count == 1) "" else "s"} will be kept but become uncategorised. ")
                        }
                        append("Its budget, if any, is removed. To keep its history, hide it instead.")
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = { vm.confirmDelete() }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = vm::cancelDelete) { Text("Cancel") } },
        )
    }
}

@Composable
private fun CategoryRow(c: CategoryEntity, onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        leadingContent = { EmojiBadge(c.emoji, Color(c.color)) },
        headlineContent = {
            Text(c.name, color = if (c.archived) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
        },
    )
    HorizontalDivider(Modifier.padding(start = 72.dp))
}
