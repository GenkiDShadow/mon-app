package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.model.AppSuggestion
import com.example.model.SuggestionCategory
import com.example.model.UiState
import com.example.ui.components.SuggestionListSkeleton
import com.example.ui.theme.YamiEmeraldOnline
import com.example.ui.theme.YamiErrorRed
import com.example.ui.theme.YamiTextPrimary
import com.example.ui.theme.YamiTextSecondary
import com.example.ui.viewmodel.SuggestionsViewModel
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SuggestionsScreen(
    viewModel: SuggestionsViewModel,
    currentUserName: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val suggestionsState by viewModel.suggestions.collectAsStateWithLifecycle()
    val isSubmitting by viewModel.isSubmitting.collectAsStateWithLifecycle()
    val isGeneratingPrompt by viewModel.isGeneratingPrompt.collectAsStateWithLifecycle()
    val generatedPrompt by viewModel.generatedPrompt.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val feedback by viewModel.feedback.collectAsStateWithLifecycle()

    val isCreator = viewModel.isCreatorAccount
    val clipboard = LocalClipboardManager.current

    var titleInput by rememberSaveable { mutableStateOf("") }
    var descInput by rememberSaveable { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(SuggestionCategory.FONCTIONNALITE) }

    val primary = MaterialTheme.colorScheme.primary
    val bg = MaterialTheme.colorScheme.background
    val surface = MaterialTheme.colorScheme.surface
    val surfaceElevated = MaterialTheme.colorScheme.surfaceVariant
    val divider = MaterialTheme.colorScheme.outline

    LaunchedEffect(feedback) {
        if (feedback != null) {
            delay(3500L)
            viewModel.clearFeedback()
        }
    }

    Scaffold(
        containerColor = bg,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = surface,
                    titleContentColor = YamiTextPrimary,
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("suggestions_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Retour",
                            tint = YamiTextPrimary,
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.suggestions_title),
                            style = MaterialTheme.typography.titleMedium.copy(
                                color = YamiTextPrimary,
                                fontWeight = FontWeight.Bold,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = stringResource(R.string.suggestions_subtitle),
                            style = MaterialTheme.typography.labelSmall.copy(color = YamiTextSecondary),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
            )
        },
        modifier = modifier,
    ) { innerPadding ->
        Box(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            val allSuggestions = (suggestionsState as? UiState.Success)?.data.orEmpty()
            val selectedSuggestions = remember(allSuggestions) {
                allSuggestions.filter { it.selectedForUpdate }
            }

            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .widthIn(max = 820.dp)
                    .fillMaxSize(),
            ) {
                item(key = "banners") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        AnimatedVisibility(visible = error != null) {
                            Surface(
                                color = YamiErrorRed.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, YamiErrorRed.copy(alpha = 0.45f), RoundedCornerShape(14.dp)),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                ) {
                                    Text(
                                        text = error.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall.copy(color = Color(0xFFFCA5A5)),
                                        modifier = Modifier.weight(1f),
                                    )
                                    TextButton(onClick = viewModel::clearError) {
                                        Text("OK", color = Color(0xFFFCA5A5))
                                    }
                                }
                            }
                        }

                        AnimatedVisibility(visible = feedback != null) {
                            Surface(
                                color = YamiEmeraldOnline.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, YamiEmeraldOnline.copy(alpha = 0.45f), RoundedCornerShape(14.dp)),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = YamiEmeraldOnline,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = feedback.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall.copy(color = YamiEmeraldOnline),
                                    )
                                }
                            }
                        }
                    }
                }

                // Creator-only Gemini Studio Card (strictly for bbantangni@gmail.com)
                if (isCreator) {
                    item(key = "creator_gemini_studio") {
                        Surface(
                            color = surface,
                            shape = RoundedCornerShape(22.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.5.dp, primary.copy(alpha = 0.65f), RoundedCornerShape(22.dp)),
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(
                                                primary.copy(alpha = 0.14f),
                                                Color.Transparent,
                                            )
                                        )
                                    )
                                    .padding(16.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(primary.copy(alpha = 0.22f)),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.AutoAwesome,
                                            contentDescription = null,
                                            tint = primary,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = stringResource(R.string.suggestions_creator_badge),
                                                style = MaterialTheme.typography.labelLarge.copy(
                                                    color = primary,
                                                    fontWeight = FontWeight.Bold,
                                                ),
                                                modifier = Modifier.testTag("suggestions_creator_badge"),
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Icon(
                                                imageVector = Icons.Rounded.Verified,
                                                contentDescription = null,
                                                tint = primary,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                        Text(
                                            text = if (selectedSuggestions.isEmpty()) {
                                                "Cochez les suggestions ci-dessous pour générer le prompt de mise à jour."
                                            } else {
                                                "${selectedSuggestions.size} suggestion(s) cochée(s) pour la prochaine mise à jour."
                                            },
                                            style = MaterialTheme.typography.bodySmall.copy(color = YamiTextSecondary),
                                        )
                                    }
                                }

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Button(
                                        onClick = viewModel::generateGeminiPrompt,
                                        enabled = selectedSuggestions.isNotEmpty() && !isGeneratingPrompt,
                                        colors = ButtonDefaults.buttonColors(containerColor = primary),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("generate_suggestions_prompt_button"),
                                    ) {
                                        if (isGeneratingPrompt) {
                                            CircularProgressIndicator(
                                                color = Color.White,
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Text("Gemini rédige...", color = Color.White, maxLines = 1)
                                        } else {
                                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = Color.White)
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = stringResource(R.string.suggestions_generate_prompt),
                                                color = Color.White,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }

                                    if (isGeneratingPrompt) {
                                        OutlinedButton(
                                            onClick = viewModel::cancelPromptGeneration,
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier
                                                .height(48.dp)
                                                .testTag("cancel_suggestions_prompt_button"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Stop,
                                                contentDescription = "Arrêter",
                                                tint = YamiErrorRed,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Arrêter", color = YamiErrorRed, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }

                                if (generatedPrompt.isNotBlank()) {
                                    Surface(
                                        color = surfaceElevated,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .border(1.dp, divider, RoundedCornerShape(14.dp))
                                            .testTag("generated_suggestions_prompt_box"),
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(max = 280.dp)
                                                .verticalScroll(rememberScrollState())
                                                .padding(12.dp),
                                        ) {
                                            Text(
                                                text = generatedPrompt,
                                                style = MaterialTheme.typography.bodySmall.copy(color = YamiTextPrimary),
                                            )
                                        }
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            clipboard.setText(AnnotatedString(generatedPrompt))
                                            viewModel.notifyCopied()
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("copy_suggestions_prompt_button"),
                                    ) {
                                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = primary)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = stringResource(R.string.suggestions_copy_prompt),
                                            color = primary,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Public Suggestion Submission Form (available to all users)
                item(key = "suggestion_form") {
                    Surface(
                        color = surface,
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, divider, RoundedCornerShape(22.dp)),
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(16.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lightbulb,
                                    contentDescription = null,
                                    tint = primary,
                                )
                                Text(
                                    text = "Proposer une amélioration",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        color = YamiTextPrimary,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                )
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                SuggestionCategory.entries.forEach { cat ->
                                    FilterChip(
                                        selected = selectedCategory == cat,
                                        onClick = { selectedCategory = cat },
                                        label = { Text(cat.label, maxLines = 1) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = primary.copy(alpha = 0.22f),
                                            selectedLabelColor = Color.White,
                                        ),
                                        modifier = Modifier.testTag("suggestion_cat_${cat.name.lowercase()}"),
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = titleInput,
                                onValueChange = { titleInput = it.take(120) },
                                label = { Text("Titre de votre idée") },
                                placeholder = { Text("Ex. Réactions animées, nouveau mini-jeu...") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("suggestion_title_input"),
                            )

                            OutlinedTextField(
                                value = descInput,
                                onValueChange = { descInput = it.take(2000) },
                                label = { Text("Détails de l'amélioration") },
                                placeholder = { Text("Décrivez comment cela améliorerait Yami...") },
                                minLines = 3,
                                maxLines = 6,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("suggestion_desc_input"),
                            )

                            Button(
                                onClick = {
                                    viewModel.submitSuggestion(
                                        authorName = currentUserName,
                                        title = titleInput,
                                        description = descInput,
                                        category = selectedCategory,
                                    ) {
                                        titleInput = ""
                                        descInput = ""
                                    }
                                },
                                enabled = !isSubmitting && titleInput.isNotBlank() && descInput.isNotBlank(),
                                colors = ButtonDefaults.buttonColors(containerColor = primary),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("suggestion_submit_button"),
                            ) {
                                if (isSubmitting) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(18.dp),
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Send,
                                        contentDescription = null,
                                        tint = Color.White,
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Envoyer la suggestion",
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }
                }

                // Suggestions Feed Header
                item(key = "suggestions_list_header") {
                    Text(
                        text = "Suggestions de la communauté (${allSuggestions.size})",
                        style = MaterialTheme.typography.titleSmall.copy(
                            color = YamiTextPrimary,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                }

                when (val state = suggestionsState) {
                    is UiState.Loading -> {
                        item(key = "suggestions_loading") {
                            SuggestionListSkeleton()
                        }
                    }

                    is UiState.Error -> {
                        item(key = "suggestions_error") {
                            Surface(
                                color = surface,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = state.message,
                                    style = MaterialTheme.typography.bodyMedium.copy(color = YamiErrorRed),
                                    modifier = Modifier.padding(16.dp),
                                )
                            }
                        }
                    }

                    is UiState.Success -> {
                        if (state.data.isEmpty()) {
                            item(key = "suggestions_empty") {
                                Surface(
                                    color = surface,
                                    shape = RoundedCornerShape(18.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = "Aucune suggestion pour le moment. Soyez le premier à proposer une idée !",
                                        style = MaterialTheme.typography.bodyMedium.copy(color = YamiTextSecondary),
                                        modifier = Modifier.padding(20.dp),
                                    )
                                }
                            }
                        } else {
                            items(state.data, key = { it.id }) { suggestion ->
                                SuggestionItemCard(
                                    suggestion = suggestion,
                                    isCreator = isCreator,
                                    canDelete = isCreator || suggestion.authorUid == viewModel.currentUserId,
                                    primary = primary,
                                    surface = surface,
                                    divider = divider,
                                    onToggleSelect = { viewModel.toggleSuggestionSelected(suggestion) },
                                    onDelete = { viewModel.deleteSuggestion(suggestion.id) },
                                )
                            }
                        }
                    }
                }

                item(key = "bottom_spacer") {
                    Spacer(modifier = Modifier.height(20.dp))
                }
            }
        }
    }
}

@Composable
private fun SuggestionItemCard(
    suggestion: AppSuggestion,
    isCreator: Boolean,
    canDelete: Boolean,
    primary: Color,
    surface: Color,
    divider: Color,
    onToggleSelect: () -> Unit,
    onDelete: () -> Unit,
) {
    val borderColor = if (suggestion.selectedForUpdate) primary else divider
    Surface(
        color = surface,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (suggestion.selectedForUpdate) 1.5.dp else 1.dp,
                color = borderColor,
                shape = RoundedCornerShape(18.dp),
            ),
    ) {
        Row(
            verticalAlignment = Alignment.Top,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            if (isCreator) {
                Checkbox(
                    checked = suggestion.selectedForUpdate,
                    onCheckedChange = { onToggleSelect() },
                    colors = CheckboxDefaults.colors(
                        checkedColor = primary,
                        uncheckedColor = YamiTextSecondary,
                    ),
                    modifier = Modifier.testTag("suggestion_checkbox_${suggestion.id}"),
                )
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        color = primary.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Text(
                            text = suggestion.parsedCategory.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = primary,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                    if (suggestion.selectedForUpdate) {
                        Surface(
                            color = YamiEmeraldOnline.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Text(
                                text = "Retenue",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = YamiEmeraldOnline,
                                    fontWeight = FontWeight.Bold,
                                ),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
                Text(
                    text = suggestion.title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        color = YamiTextPrimary,
                        fontWeight = FontWeight.Bold,
                    ),
                )
                Text(
                    text = suggestion.description,
                    style = MaterialTheme.typography.bodySmall.copy(color = YamiTextSecondary),
                )
                Text(
                    text = "Proposé par ${suggestion.authorName}",
                    style = MaterialTheme.typography.labelSmall.copy(color = YamiTextSecondary.copy(alpha = 0.8f)),
                )
            }
            if (canDelete) {
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("delete_suggestion_${suggestion.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Supprimer la suggestion",
                        tint = YamiErrorRed,
                    )
                }
            }
        }
    }
}
