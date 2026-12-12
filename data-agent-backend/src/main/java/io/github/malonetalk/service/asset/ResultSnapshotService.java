/*
 * Copyright (C) 2026 github.com/MaloneTalk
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
     * 为 context 中的用户和会话保存有界结果的数据行、来源授权信息及有效期，最后发布元信息。
     * 返回供会话保存的轻量结果引用；取消、超限或写入失败时清理本次未发布目录。
     */
    Map<String, Object> save(QuerySnapshotBo snapshot, ToolCallContext context);

    /**
     * 保存快照，并将 exportFile 中可选的 Python 输出文件复制为初始附件，支持 CSV、XLSX、JSON。
     * 数据行和附件全部成功后才发布结果引用；附件共享快照有效期，派生快照不能延长来源的有效期。
     */
    Map<String, Object> save(
            QuerySnapshotBo snapshot, ToolCallContext context, Optional<Path> exportFile);

    /**
     * 将完整结果和自动生成的 CSV 作为同一个快照发布，供超过聊天展示范围的 Python 结果下载。
     * 调用方先检查导出权限；生成 CSV 期间持续检查取消和有效期，附件失败时整个新快照不发布。
     */
    Map<String, Object> saveWithCsv(QuerySnapshotBo snapshot, ToolCallContext context);

    /**
     * 按结果 ID 读取已发布描述，要求保存用户和会话均与 context 一致，并检查有效期和取消状态。
     * 不存在或尚未发布时返回 empty；不读取数据行，也不代替调用方的 SQL 来源权限重验。
     */
    Optional<QuerySnapshotBo> findMetadata(String resultId, ToolCallContext context);

    /**
     * 将已读取的持久化元信息转换为不含数据行的快照描述，并附上实际到期时间。
     * 过期时拒绝；此转换不单独检查归属或数据权限。
     */
    QuerySnapshotBo describe(ResultSnapshotMetadataBo metadata);

    /**
     * 读取指定结果的持久化元信息，按 scope 限制保存用户并确认快照尚未过期。
     * 不存在或超出范围时按资源不存在处理；会话归属及来源 SQL 权限仍由后续业务检查。
     */
    ResultSnapshotMetadataBo requireAccessible(String resultId, AccessScope scope);

    /**
     * 枚举本地所有已发布且未过期的快照元信息，不读取数据行，跳过无法读取的异常条目。
     * 返回结果尚未按用户过滤，资产列表调用方必须再按访问范围和会话筛选。
     */
    List<ResultSnapshotMetadataBo> listAvailable();

    /**
     * 根据 snapshot 的结果 ID 重读持久化描述，确认其属于 context 的用户和会话后加载全部已保存行。
     * 读取前、读取中及返回前检查取消和有效期；调用方须先完成来源 SQL 权限重验。
     */
    QuerySnapshotBo loadRows(QuerySnapshotBo snapshot, ToolCallContext context);

    /**
     * 为已有快照生成或替换 CSV 附件及 title 展示描述，沿用原结果 ID 和有效期。
     * 校验用户、会话归属并在转换及发布时检查取消；调用方先保证结果已授权且完整、未截断。
     */
    ResultExportAttachmentBo publishCsv(
            QuerySnapshotBo snapshot, String title, ToolCallContext context);

    /**
     * 列出指定有效快照中实际存在的导出附件及其格式、标题和创建时间。
     * 调用方须先按访问范围筛选 metadata；历史 Python 附件没有独立展示描述时使用默认标题。
     */
    List<ResultExportAttachmentBo> listAttachments(ResultSnapshotMetadataBo metadata);

    /**
     * 检查快照在 scope 范围内且所属会话可访问后，删除指定格式的附件和展示描述。
     * 保留快照数据行、元信息及其他格式附件；快照过期或目标附件不存在时拒绝删除。
     */
    void deleteAttachment(String resultId, String format, AccessScope scope);

    /**
     * 按 user 身份检查快照及会话归属，重新验证当前来源数据源、表列权限和 JOIN 规则，再打开附件。
     * format 省略时优先使用初始输出格式，否则默认 CSV；返回已打开资源、字节数和格式，不加载数据行。
     */
    ResultDownloadBo resolveDownload(String resultId, Optional<String> format, UserContextBo user);

    /**
     * 清理已到期快照，以及修改时间超过保留期的未发布孤立目录，连同数据行和所有附件一起移除。
     * 每轮最多删除 100 个目录；单个目录读取或删除失败时记录问题并继续处理其他目录。
     */
    void cleanExpired();
}
