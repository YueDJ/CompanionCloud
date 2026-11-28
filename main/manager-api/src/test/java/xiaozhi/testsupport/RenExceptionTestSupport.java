package xiaozhi.testsupport;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;

import org.springframework.context.MessageSource;

import xiaozhi.common.utils.MessageUtils;

public final class RenExceptionTestSupport {
    private RenExceptionTestSupport() {
    }

    public static void installMessageSource() {
        try {
            MessageSource source = mock(MessageSource.class);
            when(source.getMessage(anyString(), any(Object[].class), any()))
                    .thenReturn("test-message");
            Field field = MessageUtils.class.getDeclaredField("messageSource");
            field.setAccessible(true);
            field.set(null, source);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
