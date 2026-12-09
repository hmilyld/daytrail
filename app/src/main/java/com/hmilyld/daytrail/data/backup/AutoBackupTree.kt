package com.hmilyld.daytrail.data.backup

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import java.io.IOException

/**
 * 自动备份目标文件夹上的操作，全部走 SAF（`DocumentsContract`）。
 *
 * 不引 `androidx.documentfile`：这里只需要建文件、列目录、改名、删除四件事，
 * 一个依赖换来的是一层包装，出错时反而看不清是 provider 的问题还是包装的问题。
 *
 * 所有方法都可能抛 `SecurityException`（授权失效）或 `IOException`（provider 异常、
 * 云盘离线、空间不足）。**不在这里吞异常**：分类是 runner 的职责，
 * 这里悄悄返回 false 只会让「为什么没备份」无从查起。
 */
class AutoBackupTree(
    private val context: Context,
) {
    private val resolver: ContentResolver
        get() = context.contentResolver

    /**
     * 把选中的目录变成持久授权。
     *
     * 不加写权限的授权在后台任务里必然失败，所以这里固定要 READ|WRITE。
     */
    fun takePersistablePermission(treeUri: Uri) {
        resolver.takePersistableUriPermission(
            treeUri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
        )
    }

    /**
     * 授权是否还在。
     *
     * 只用于界面提示与快速判断；**不能**作为唯一判据：目录被删掉时授权仍然存在，
     * 真正的问题要等写入时才暴露。
     */
    fun hasPermission(treeUri: Uri): Boolean =
        resolver.persistedUriPermissions.any { permission ->
            permission.uri == treeUri && permission.isReadPermission && permission.isWritePermission
        }

    /** 文件夹显示名，取不到就返回 null（界面退回显示「已选择的文件夹」）。 */
    fun displayName(treeUri: Uri): String? =
        runCatching {
            resolver
                .query(
                    treeDocumentUri(treeUri),
                    arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                    null,
                    null,
                    null,
                )?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()

    fun createFile(
        treeUri: Uri,
        name: String,
        mimeType: String = MIME_ZIP,
    ): Uri =
        DocumentsContract.createDocument(resolver, treeDocumentUri(treeUri), mimeType, name)
            ?: throw IOException("目标文件夹拒绝创建文件")

    /** 新建文档的 document id。改名与删除都要用它。 */
    fun documentIdOf(documentUri: Uri): String = DocumentsContract.getDocumentId(documentUri)

    fun list(treeUri: Uri): List<AutoBackupEntry> {
        val childrenUri =
            DocumentsContract.buildChildDocumentsUriUsingTree(
                treeUri,
                DocumentsContract.getTreeDocumentId(treeUri),
            )
        val projection =
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            )
        return resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    val id = cursor.getString(0) ?: continue
                    val name = cursor.getString(1) ?: continue
                    add(
                        AutoBackupEntry(
                            documentId = id,
                            name = name,
                            lastModifiedMs = cursor.getLong(2),
                        ),
                    )
                }
            }
        } ?: emptyList()
    }

    /** 改名。不支持改名的 provider 由 runner 在建文件前就用 [supportsRename] 挡掉。 */
    fun rename(
        treeUri: Uri,
        documentId: String,
        newName: String,
    ): Boolean =
        runCatching {
            DocumentsContract.renameDocument(
                resolver,
                documentUri(treeUri, documentId),
                newName,
            ) != null
        }.getOrDefault(false)

    /** 删除。清理旧份失败不该让整次备份判失败，所以这里返回布尔而不是抛。 */
    fun delete(
        treeUri: Uri,
        documentId: String,
    ): Boolean =
        runCatching {
            DocumentsContract.deleteDocument(resolver, documentUri(treeUri, documentId))
        }.getOrDefault(false)

    /**
     * provider 是否支持改名。
     *
     * 写入流程依赖这一步：支持改名时先写 `.part` 再改成 `.zip`，避免进程被杀留下
     * 半截文件混进保留策略；不支持时只能直写正式名，失败即删。
     */
    fun supportsRename(treeUri: Uri): Boolean =
        runCatching {
            resolver
                .query(
                    treeDocumentUri(treeUri),
                    arrayOf(DocumentsContract.Document.COLUMN_FLAGS),
                    null,
                    null,
                    null,
                )?.use { cursor ->
                    cursor.moveToFirst() &&
                        (cursor.getInt(0) and DocumentsContract.Document.FLAG_SUPPORTS_RENAME) != 0
                } ?: false
        }.getOrDefault(false)

    /**
     * 可写探测：选完文件夹立刻试建一个文件再删掉。
     *
     * 只读 provider、配额受限的账号、刚被撤销的授权都能当场发现，
     * 不必等到第一次备份失败（那时用户已经忘了自己选过什么）。
     */
    fun probeWritable(treeUri: Uri): Boolean {
        val probe =
            runCatching { createFile(treeUri, PROBE_NAME) }.getOrNull() ?: return false
        return delete(treeUri, DocumentsContract.getDocumentId(probe))
    }

    private fun treeDocumentUri(treeUri: Uri): Uri =
        DocumentsContract.buildDocumentUriUsingTree(
            treeUri,
            DocumentsContract.getTreeDocumentId(treeUri),
        )

    private fun documentUri(
        treeUri: Uri,
        documentId: String,
    ): Uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, documentId)

    private companion object {
        const val MIME_ZIP = "application/zip"

        /** 探测文件名带前缀，清理孤儿时能被一并扫到。 */
        const val PROBE_NAME = "daytrail-auto-probe.tmp"
    }
}
