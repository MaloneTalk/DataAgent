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
package io.github.malonetalk.infrastructure.datasource;

/** 后端内置 JDBC 驱动的唯一定义；元数据库或 CSV 默认驱动变化时优先调整这里。 */
public final class BuiltinJdbcDriver {

    public static final int ID = 0;
    public static final String NAME = "MySQL";
    public static final String GROUP_ID = "com.mysql";
    public static final String ARTIFACT_ID = "mysql-connector-j";
    public static final String DRIVER_CLASS_NAME = "com.mysql.cj.jdbc.Driver";
    public static final String DESCRIPTION = "后端内置 MySQL 驱动";
    public static final DataSourceType TEMPLATE = DataSourceType.MYSQL;

    private static final String VERSION_FALLBACK = "built-in";

    private BuiltinJdbcDriver() {}

    public static boolean isBuiltinId(Integer id) {
        return id != null && id == ID;
    }

    public static boolean matchesCoordinates(String groupId, String artifactId, String version) {
        return GROUP_ID.equals(groupId)
                && ARTIFACT_ID.equals(artifactId)
                && version().equals(version);
    }

    public static String version() {
        try {
            Package driverPackage = Class.forName(DRIVER_CLASS_NAME).getPackage();
            String version =
                    driverPackage == null ? null : driverPackage.getImplementationVersion();
            return version == null || version.isBlank() ? VERSION_FALLBACK : version;
        } catch (Throwable ignored) {
            return VERSION_FALLBACK;
        }
    }
}
