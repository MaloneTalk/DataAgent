/*
 * Copyright (C) 2026-2027 github.com/MaloneTalk
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License, or any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 * limitations under the License.
 */
package io.github.malonetalk.service.asset;

import io.github.malonetalk.model.bo.AccessScope;
import io.github.malonetalk.model.bo.QuerySnapshotBo;
import io.github.malonetalk.model.bo.ResultDownloadBo;
import io.github.malonetalk.model.bo.ResultExportAttachmentBo;
import io.github.malonetalk.model.bo.ResultSnapshotMetadataBo;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.bo.UserContextBo;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** 结果快照业务契约；实现与事务边界位于 impl 包。 */
public interface ResultSnapshotService {

    /**
     * 为 context 中的用户和会话保存有界结果的数据行及来源授权信息，最后发布元信息。
     * 返回供会话保存的轻量结果引用；取消、超限或写入失败时清理本次未发布目录。
     */
    Map<String, Object> save(QuerySnapshotBo snapshot, ToolCallContext context);

    /**
     * 保存快照，并将 exportFile 中可选的 Python 输出文件复制为初始附件，支持 CSV、XLSX、JSON。
     * 数据行和附件全部成功后才发布结果引用；所有文件保存在该会话独立的快照目录。
     */
    Map<String, Object> save(
            QuerySnapshotBo snapshot, ToolCallContext context, Optional<Path> exportFile);

    /**
     * 将完整结果和自动生成的 CSV 作为同一个快照发布，供超过聊天展示范围的 Python 结果下载。
     * 调用方先检查导出权限；生成 CSV 期间持续检查取消状态，附件失败时整个新快照不发布。
     */
    Map<String, Object> saveWithCsv(QuerySnapshotBo snapshot, ToolCallContext context);

    /**
     * 按结果 ID 读取已发布描述，要求保存用户和会话均与 context 一致，并检查取消状态。
     * 不存在或尚未发布时返回 empty；不读取数据行，也不代替调用方的 SQL 来源权限重验。
     */
    Optional<QuerySnapshotBo> findMetadata(String resultId, ToolCallContext context);

    /**
     * 将已读取的持久化元信息转换为不含数据行的快照描述。
     * 此转换不单独检查归属或数据权限。
     */
    QuerySnapshotBo describe(ResultSnapshotMetadataBo metadata);

    /**
     * 读取指定会话内结果的持久化元信息，并按 scope 限制保存用户。
     * 不存在、会话不匹配或超出范围时按资源不存在处理；来源 SQL 权限由后续业务检查。
     */
    ResultSnapshotMetadataBo requireAccessible(
            String sessionId, String resultId, AccessScope scope);

    /**
     * 枚举 scope 内已发布的快照元信息，可限定到指定会话；不读取数据行，跳过无法读取的异常条目。
     * 用户和会话筛选在此服务完成，不将其他用户或会话的元信息交给调用方。
     */
    List<ResultSnapshotMetadataBo> listAvailable(AccessScope scope, Optional<String> sessionId);

    /**
     * 根据 snapshot 的结果 ID 重读持久化描述，确认其属于 context 的用户和会话后加载全部已保存行。
     * 读取前、读取中及返回前检查取消状态；调用方须先完成来源 SQL 权限重验。
     */
    QuerySnapshotBo loadRows(QuerySnapshotBo snapshot, ToolCallContext context);

    /**
     * 为已有快照生成或替换 CSV 附件及 title 展示描述，沿用原会话和结果 ID。
     * 校验用户、会话归属并在转换及发布时检查取消；调用方先保证结果已授权且完整、未截断。
     */
    ResultExportAttachmentBo publishCsv(
            QuerySnapshotBo snapshot, String title, ToolCallContext context);

    /**
     * 列出指定已发布快照中实际存在的导出附件及其格式、标题和创建时间。
     * 调用方须先按访问范围筛选 metadata；历史 Python 附件没有独立展示描述时使用默认标题。
     */
    List<ResultExportAttachmentBo> listAttachments(ResultSnapshotMetadataBo metadata);

    /**
     * 检查指定会话内快照在 scope 范围内且会话可访问后，删除指定格式的附件和展示描述。
     * 保留快照数据行、元信息及其他格式附件；快照或目标附件不存在时拒绝删除。
     */
    void deleteAttachment(String sessionId, String resultId, String format, AccessScope scope);

    /**
     * 按 user 身份检查快照及会话归属，重新验证当前来源数据源、表列权限和 JOIN 规则，再打开附件。
     * format 省略时优先使用初始输出格式，否则默认 CSV；返回已打开资源、字节数和格式，不加载数据行。
     */
    ResultDownloadBo resolveDownload(
            String sessionId, String resultId, Optional<String> format, UserContextBo user);
}
