package xiaozhi.common.tenant;

import java.util.Locale;
import java.util.Set;

import org.apache.commons.lang3.StringUtils;

import com.baomidou.mybatisplus.extension.plugins.handler.TenantLineHandler;

import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.StringValue;
import xiaozhi.common.exception.ErrorCode;
import xiaozhi.common.exception.RenException;
import xiaozhi.modules.security.user.SecurityUser;

/**
 * 仅对业务数据表自动注入 tenant_id。平台目录、系统表和显式系统作用域不会被过滤。
 */
public class CompanionTenantLineHandler implements TenantLineHandler {
    private static final Set<String> TENANT_TABLES = Set.of(
            "ai_agent",
            "ai_device",
            "ai_rag_dataset",
            "ai_rag_knowledge_document",
            "ai_voice_clone",
            "ai_agent_voice_print",
            "ai_agent_chat_history",
            "ai_agent_chat_audio",
            "ai_agent_tag",
            "ai_agent_tag_relation",
            "ai_agent_correct_word_file",
            "ai_agent_correct_word_item",
            "ai_agent_correct_word_mapping",
            "ai_agent_chat_title",
            "ai_device_address_book");

    @Override
    public Expression getTenantId() {
        String tenantId = TenantContext.getTenantId();
        if (StringUtils.isBlank(tenantId)) {
            throw new RenException(ErrorCode.TENANT_NOT_ASSIGNED);
        }
        return new StringValue(tenantId);
    }

    @Override
    public String getTenantIdColumn() {
        return "tenant_id";
    }

    @Override
    public boolean ignoreTable(String tableName) {
        if (TenantContext.isSystemScope() || SecurityUser.isSuperAdmin()) {
            return true;
        }
        return tableName == null
                || !TENANT_TABLES.contains(tableName.toLowerCase(Locale.ROOT));
    }
}
