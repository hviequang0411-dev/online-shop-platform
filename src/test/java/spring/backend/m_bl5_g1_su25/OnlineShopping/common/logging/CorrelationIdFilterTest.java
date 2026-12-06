package spring.backend.m_bl5_g1_su25.OnlineShopping.common.logging;

import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class CorrelationIdFilterTest {

    private final CorrelationIdFilter filter = new CorrelationIdFilter();

    @Test
    void generatesIdPutsItInMdcDuringRequestAndEchoesHeader() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/guest");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> seenInMdc = new AtomicReference<>();

        filter.doFilter(request, response, new MockFilterChain() {
            @Override
            public void doFilter(jakarta.servlet.ServletRequest req, jakarta.servlet.ServletResponse res) {
                seenInMdc.set(MDC.get(CorrelationIdFilter.MDC_KEY));
            }
        });

        String header = response.getHeader(CorrelationIdFilter.REQUEST_ID_HEADER);
        assertThat(header).isNotBlank();
        assertThat(seenInMdc.get()).isEqualTo(header);
        assertThat(MDC.get(CorrelationIdFilter.MDC_KEY)).as("MDC is cleared after the request").isNull();
    }

    @Test
    void reusesSafeIncomingRequestId() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/guest");
        request.addHeader(CorrelationIdFilter.REQUEST_ID_HEADER, "abc-123_XYZ.9");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, new MockFilterChain());

        assertThat(response.getHeader(CorrelationIdFilter.REQUEST_ID_HEADER)).isEqualTo("abc-123_XYZ.9");
    }

    @Test
    void replacesUnsafeIncomingRequestId() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/guest");
        request.addHeader(CorrelationIdFilter.REQUEST_ID_HEADER, "evil\nINFO forged log line");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, new MockFilterChain());

        assertThat(response.getHeader(CorrelationIdFilter.REQUEST_ID_HEADER))
                .isNotEqualTo("evil\nINFO forged log line")
                .matches("[0-9a-f-]{36}");
    }
}
