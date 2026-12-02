package io.github.nianztianp.yurusaka.ui.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.nianztianp.yurusaka.core.export.ImportException
import io.github.nianztianp.yurusaka.data.sync.UserDataTransfer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject

/** Result of the last export / import, shown once in the UI. */
sealed interface TransferMessage {
    data object Exported : TransferMessage
    data class Imported(val rows: Int) : TransferMessage
    data class ImportFailed(val reason: String) : TransferMessage
    data object IoFailed : TransferMessage
}

@HiltViewModel
class DataSyncViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val transfer: UserDataTransfer,
) : ViewModel() {

    private val _message = MutableStateFlow<TransferMessage?>(null)
    val message: StateFlow<TransferMessage?> = _message.asStateFlow()

    fun export(target: Uri) {
        viewModelScope.launch {
            _message.value = try {
                val text = transfer.export()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(target, "wt")?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                        ?: throw IOException("cannot open $target")
                }
                TransferMessage.Exported
            } catch (e: IOException) {
                TransferMessage.IoFailed
            }
        }
    }

    fun import(source: Uri) {
        viewModelScope.launch {
            _message.value = try {
                val text = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(source)?.use { String(it.readBytes(), Charsets.UTF_8) }
                        ?: throw IOException("cannot open $source")
                }
                TransferMessage.Imported(transfer.import(text))
            } catch (e: ImportException) {
                TransferMessage.ImportFailed(e.message ?: "")
            } catch (e: IOException) {
                TransferMessage.IoFailed
            }
        }
    }

    fun onMessageShown() {
        _message.value = null
    }
}
