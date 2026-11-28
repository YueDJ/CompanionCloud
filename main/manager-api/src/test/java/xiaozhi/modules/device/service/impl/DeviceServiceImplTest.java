package xiaozhi.modules.device.service.impl;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.mockito.ArgumentCaptor;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.core.conditions.Wrapper;

import xiaozhi.common.redis.RedisUtils;
import xiaozhi.common.tenant.TenantContext;
import xiaozhi.common.user.UserDetail;
import xiaozhi.common.exception.ErrorCode;
import xiaozhi.common.exception.RenException;
import xiaozhi.modules.device.dao.DeviceDao;
import xiaozhi.modules.device.dto.DeviceManualAddDTO;
import xiaozhi.modules.device.entity.DeviceEntity;
import xiaozhi.modules.device.service.DeviceAddressBookService;
import xiaozhi.modules.device.service.OtaService;
import xiaozhi.modules.agent.dao.AgentDao;
import xiaozhi.modules.agent.entity.AgentEntity;
import xiaozhi.modules.security.user.SecurityUser;
import xiaozhi.modules.sys.service.SysParamsService;
import xiaozhi.modules.sys.service.SysUserUtilService;
import xiaozhi.modules.tenant.service.TenantAccessGuard;
import xiaozhi.modules.tenant.service.TenantQuotaService;
import xiaozhi.testsupport.RenExceptionTestSupport;

@DisplayName("设备归属校验回归测试")
class DeviceServiceImplTest {

    private static final String MAC = "00:11:22:33:44:55";
    private static final long USER_ID = 1L;
    private static final long OTHER_USER_ID = 2L;
    private static final String TENANT_ID = "tenant-a";
    private static final String OTHER_TENANT_ID = "tenant-b";

    @BeforeEach
    void setTenant() {
        TenantContext.setTenantId(TENANT_ID);
    }

    @AfterEach
    void clearTenant() {
        TenantContext.clear();
    }

    @Test
    @DisplayName("设备属于当前用户时返回设备")
    void deviceOwnedByCurrentUserIsReturned() {
        DeviceEntity device = device(USER_ID);
        DeviceServiceImpl service = serviceWithDeviceDao(daoReturning(device));

        try (MockedStatic<SecurityUser> securityUser = mockStatic(SecurityUser.class)) {
            securityUser.when(SecurityUser::getUser).thenReturn(user(USER_ID));

            assertSame(device, service.getOwnedDeviceByMacAddress(MAC));
        }
    }

    @Test
    @DisplayName("同租户其他用户的设备按租户共享规则返回")
    void deviceOwnedByAnotherUserInSameTenantIsReturned() {
        DeviceEntity device = device(OTHER_USER_ID);
        DeviceServiceImpl service = serviceWithDeviceDao(daoReturning(device));

        try (MockedStatic<SecurityUser> securityUser = mockStatic(SecurityUser.class)) {
            securityUser.when(SecurityUser::getUser).thenReturn(user(USER_ID));

            assertSame(device, service.getOwnedDeviceByMacAddress(MAC));
        }
    }

    @Test
    @DisplayName("其他租户的设备按查不到处理")
    void deviceOwnedByAnotherTenantIsHidden() {
        DeviceEntity device = device(OTHER_USER_ID, "device-other-tenant");
        device.setTenantId(OTHER_TENANT_ID);
        DeviceServiceImpl service = serviceWithDeviceDao(daoReturning(device));

        try (MockedStatic<SecurityUser> securityUser = mockStatic(SecurityUser.class)) {
            securityUser.when(SecurityUser::getUser).thenReturn(user(USER_ID));

            assertNull(service.getOwnedDeviceByMacAddress(MAC));
        }
    }

    @Test
    @DisplayName("设备未登记时按查不到处理")
    void unregisteredDeviceIsHidden() {
        DeviceServiceImpl service = serviceWithDeviceDao(daoReturning(List.of()));

        try (MockedStatic<SecurityUser> securityUser = mockStatic(SecurityUser.class)) {
            securityUser.when(SecurityUser::getUser).thenReturn(user(USER_ID));

            assertNull(service.getOwnedDeviceByMacAddress(MAC));
        }
    }

    @Test
    @DisplayName("设备没有归属人时按查不到处理")
    void unboundDeviceIsHidden() {
        DeviceEntity device = device(null);
        device.setTenantId(null);
        DeviceServiceImpl service = serviceWithDeviceDao(daoReturning(device));

        try (MockedStatic<SecurityUser> securityUser = mockStatic(SecurityUser.class)) {
            securityUser.when(SecurityUser::getUser).thenReturn(user(USER_ID));

            assertNull(service.getOwnedDeviceByMacAddress(MAC));
        }
    }

    @Test
    @DisplayName("没有登录用户时按查不到处理")
    void anonymousCallerGetsNothing() {
        DeviceServiceImpl service = serviceWithDeviceDao(daoReturning(device(USER_ID)));

        // 匿名调用的实际形态：getUser() 返回空对象，id 是空的，不是返回 null
        try (MockedStatic<SecurityUser> securityUser = mockStatic(SecurityUser.class)) {
            securityUser.when(SecurityUser::getUser).thenReturn(new UserDetail());
            TenantContext.clear();

            assertNull(service.getOwnedDeviceByMacAddress(MAC));
        }
    }

    @Test
    @DisplayName("库里同一 MAC 有两行只差大小写时，取第一条做归属校验，不再抛异常")
    void duplicateMacDifferingOnlyInCaseStillReturnsTheDevice() {
        DeviceEntity first = device(USER_ID, "device-1");
        DeviceEntity second = device(USER_ID, "device-2");
        DeviceServiceImpl service = serviceWithDeviceDao(daoReturning(List.of(first, second)));

        try (MockedStatic<SecurityUser> securityUser = mockStatic(SecurityUser.class)) {
            securityUser.when(SecurityUser::getUser).thenReturn(user(USER_ID));

            assertSame(first, service.getOwnedDeviceByMacAddress(MAC));
        }
    }

    @Test
    @DisplayName("解绑自己的设备时，通讯录跟着一起清")
    void unbindOwnDeviceClearsItsAddressBook() {
        DeviceDao dao = mock(DeviceDao.class);
        when(dao.selectById("device-1")).thenReturn(device(USER_ID, "device-1"));
        DeviceAddressBookService addressBookService = mock(DeviceAddressBookService.class);
        DeviceServiceImpl service = serviceWithDao(dao, addressBookService);

        service.unbindDevice(USER_ID, "device-1");

        verify(dao).delete(any(UpdateWrapper.class));
        verify(addressBookService).deleteByMacAddresses(List.of(MAC));
    }

    @Test
    @DisplayName("同租户管理员可解绑其他用户绑定的设备")
    void unbindDeviceOwnedByAnotherUserInSameTenant() {
        DeviceDao dao = mock(DeviceDao.class);
        when(dao.selectById("device-1")).thenReturn(device(OTHER_USER_ID, "device-1"));
        DeviceAddressBookService addressBookService = mock(DeviceAddressBookService.class);
        DeviceServiceImpl service = serviceWithDao(dao, addressBookService);

        service.unbindDevice(USER_ID, "device-1");

        verify(dao).delete(any(UpdateWrapper.class));
        verify(addressBookService).deleteByMacAddresses(List.of(MAC));
    }

    @Test
    @DisplayName("跨租户解绑时什么都不删")
    void unbindDeviceFromAnotherTenantDeletesNothing() {
        DeviceDao dao = mock(DeviceDao.class);
        DeviceEntity device = device(OTHER_USER_ID, "device-1");
        device.setTenantId(OTHER_TENANT_ID);
        when(dao.selectById("device-1")).thenReturn(device);
        DeviceAddressBookService addressBookService = mock(DeviceAddressBookService.class);
        DeviceServiceImpl service = serviceWithDao(dao, addressBookService);

        service.unbindDevice(USER_ID, "device-1");

        verify(dao, never()).delete(any(UpdateWrapper.class));
        verify(addressBookService, never()).deleteByMacAddresses(anyList());
    }

    @Test
    @DisplayName("查询全部虚拟伙伴时返回终端及其当前人格名称")
    void allPartnersContainDeviceAndCurrentPersonaNames() {
        DeviceDao deviceDao = mock(DeviceDao.class);
        DeviceEntity first = device(USER_ID, "device-1");
        first.setAgentId("agent-1");
        DeviceEntity second = device(USER_ID, "device-2");
        second.setAgentId("agent-2");
        when(deviceDao.selectList(any())).thenReturn(List.of(first, second));

        AgentDao agentDao = mock(AgentDao.class);
        AgentEntity firstAgent = new AgentEntity();
        firstAgent.setId("agent-1");
        firstAgent.setAgentName("儿童故事人格");
        AgentEntity secondAgent = new AgentEntity();
        secondAgent.setId("agent-2");
        secondAgent.setAgentName("长辈陪伴人格");
        when(agentDao.selectList(any())).thenReturn(List.of(firstAgent, secondAgent));

        DeviceServiceImpl service = new DeviceServiceImpl(
                deviceDao, mock(SysUserUtilService.class), mock(SysParamsService.class),
                mock(RedisUtils.class), mock(OtaService.class), mock(DeviceAddressBookService.class),
                agentDao, null, null) {
            {
                this.baseDao = deviceDao;
            }
        };

        var partners = service.getAllUserDeviceList();

        assertEquals(2, partners.size());
        assertEquals("agent-1", partners.get(0).getAgentId());
        assertEquals("儿童故事人格", partners.get(0).getAgentName());
        assertEquals("agent-2", partners.get(1).getAgentId());
        assertEquals("长辈陪伴人格", partners.get(1).getAgentName());

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Wrapper<AgentEntity>> agentQuery = ArgumentCaptor.forClass(Wrapper.class);
        verify(agentDao).selectList(agentQuery.capture());
        assertTrue(agentQuery.getValue().getSqlSegment().contains("tenant_id"));
    }

    @Test
    @DisplayName("超级管理员读取虚拟伙伴也必须显式锁定当前空间")
    void allPartnersQueryExplicitlyFiltersCurrentTenant() {
        DeviceDao deviceDao = mock(DeviceDao.class);
        when(deviceDao.selectList(any())).thenReturn(List.of());
        DeviceServiceImpl service = new DeviceServiceImpl(
                deviceDao, mock(SysUserUtilService.class), mock(SysParamsService.class),
                mock(RedisUtils.class), mock(OtaService.class), mock(DeviceAddressBookService.class),
                mock(AgentDao.class), null, null) {
            {
                this.baseDao = deviceDao;
            }
        };

        service.getAllUserDeviceList();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<QueryWrapper<DeviceEntity>> query = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(deviceDao).selectList(query.capture());
        assertTrue(query.getValue().getSqlSegment().contains("tenant_id"));
        assertEquals(TENANT_ID, query.getValue().getParamNameValuePairs().values().iterator().next());
    }

    @Test
    @DisplayName("伙伴配额已满时手动添加伙伴会被阻止")
    void manualAddDeviceStopsWhenCompanionQuotaIsFull() {
        RenExceptionTestSupport.installMessageSource();
        DeviceDao deviceDao = mock(DeviceDao.class);
        AgentDao agentDao = mock(AgentDao.class);
        TenantAccessGuard accessGuard = mock(TenantAccessGuard.class);
        TenantQuotaService quotaService = mock(TenantQuotaService.class);
        AgentEntity agent = new AgentEntity();
        agent.setId("agent-1");
        agent.setTenantId(TENANT_ID);
        when(accessGuard.requireMember()).thenReturn(TENANT_ID);
        when(agentDao.selectById("agent-1")).thenReturn(agent);
        when(deviceDao.selectOne(any())).thenReturn(null);
        doThrow(new RenException(ErrorCode.TENANT_DEVICE_QUOTA_EXCEEDED))
                .when(quotaService).requireDeviceCapacity(TENANT_ID);
        DeviceServiceImpl service = new DeviceServiceImpl(
                deviceDao, mock(SysUserUtilService.class), mock(SysParamsService.class),
                mock(RedisUtils.class), mock(OtaService.class), mock(DeviceAddressBookService.class),
                agentDao, accessGuard, quotaService) {
            {
                this.baseDao = deviceDao;
            }
        };
        DeviceManualAddDTO dto = new DeviceManualAddDTO();
        dto.setAgentId("agent-1");
        dto.setMacAddress(MAC);

        RenException error = assertThrows(RenException.class,
                () -> service.manualAddDevice(USER_ID, dto));

        assertEquals(ErrorCode.TENANT_DEVICE_QUOTA_EXCEEDED, error.getCode());
        verify(deviceDao, never()).insert(any(DeviceEntity.class));
    }

    private DeviceServiceImpl serviceWithDao(DeviceDao dao, DeviceAddressBookService addressBookService) {
        // baseDao 由父类持有，子类内部赋给 this，测试类自己碰不到它
        return new DeviceServiceImpl(
                dao, mock(SysUserUtilService.class), mock(SysParamsService.class),
                mock(RedisUtils.class), mock(OtaService.class), addressBookService, null, null, null) {
            {
                this.baseDao = dao;
            }
        };
    }

    private DeviceServiceImpl serviceWithDeviceDao(DeviceDao dao) {
        return serviceWithDao(dao, mock(DeviceAddressBookService.class));
    }

    private DeviceDao daoReturning(DeviceEntity device) {
        return daoReturning(List.of(device));
    }

    private DeviceDao daoReturning(List<DeviceEntity> rows) {
        DeviceDao dao = mock(DeviceDao.class);
        when(dao.selectList(any())).thenReturn(rows);
        return dao;
    }

    private DeviceEntity device(Long userId) {
        return device(userId, null);
    }

    private DeviceEntity device(Long userId, String id) {
        DeviceEntity entity = new DeviceEntity();
        entity.setId(id);
        entity.setMacAddress(MAC);
        entity.setUserId(userId);
        entity.setTenantId(TENANT_ID);
        return entity;
    }

    private UserDetail user(long id) {
        UserDetail user = new UserDetail();
        user.setId(id);
        user.setTenantId(TENANT_ID);
        return user;
    }
}
