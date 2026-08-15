package com.yighy.jsonlchat.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yighy.jsonlchat.R
import com.yighy.jsonlchat.ui.components.MorphingHero
import com.yighy.jsonlchat.ui.theme.spacing

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SetupScreen(
    onFolderSelected: (Uri) -> Unit
) {
    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) onFolderSelected(uri)
    }

    Scaffold { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(MaterialTheme.spacing.section),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            MorphingHero(
                icon = Icons.Rounded.FolderOpen,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                size = 180.dp,
                iconSize = 76.dp
            )
            Spacer(modifier = Modifier.height(MaterialTheme.spacing.section))
            Text(
                text = stringResource(R.string.welcome_title),
                style = MaterialTheme.typography.headlineMediumEmphasized,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(MaterialTheme.spacing.large))
            Text(
                text = stringResource(R.string.setup_description),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(MaterialTheme.spacing.section + MaterialTheme.spacing.small))
            // Extra-large expressive button: this is the only action on the screen, so it
            // gets the largest size in the scale and morphs on press.
            Button(
                onClick = { folderPicker.launch(null) },
                // The resting shape stays the default pill; only the pressed silhouette
                // scales with the button size.
                shapes = ButtonDefaults.shapes(
                    pressedShape = ButtonDefaults.extraLargePressedShape
                ),
                contentPadding = ButtonDefaults.ExtraLargeContentPadding,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = ButtonDefaults.ExtraLargeContainerHeight)
            ) {
                Icon(
                    Icons.Rounded.FolderOpen,
                    contentDescription = null,
                    modifier = Modifier.size(ButtonDefaults.ExtraLargeIconSize)
                )
                Spacer(modifier = Modifier.width(ButtonDefaults.ExtraLargeIconSpacing))
                Text(
                    stringResource(R.string.select_workspace),
                    style = MaterialTheme.typography.headlineSmallEmphasized
                )
            }
        }
    }
}
