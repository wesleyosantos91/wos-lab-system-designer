package io.github.wesleyosantos91.web.api.filter;

import io.github.wesleyosantos91.shared.correlation.MdcKeys;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class CorrelationIdFilterTest {

    private final CorrelationIdFilter filter = new CorrelationIdFilter();

    @Test
    void generatesCorrelationIdWhenHeaderIsAbsentAndEchoesItInTheResponse() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/v1/payments");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        String correlationId = response.getHeader(CorrelationIdFilter.CORRELATION_ID_HEADER);
        assertThat(correlationId).isNotBlank();
        verify(chain).doFilter(request, response);
        assertThat(MDC.get(MdcKeys.CORRELATION_ID)).isNull();
    }

    @Test
    void reusesIncomingCorrelationIdHeader() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/v1/payments");
        request.addHeader(CorrelationIdFilter.CORRELATION_ID_HEADER, "incoming-correlation-id");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        assertThat(response.getHeader(CorrelationIdFilter.CORRELATION_ID_HEADER)).isEqualTo("incoming-correlation-id");
    }

    @Test
    void populatesMdcWithCorrelationAndClientIdWhileTheChainRuns() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/v1/payments");
        request.addHeader(CorrelationIdFilter.CORRELATION_ID_HEADER, "corr-42");
        request.addHeader(CorrelationIdFilter.CLIENT_ID_HEADER, "client-42");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);
        var observedCorrelationId = new String[1];
        var observedClientId = new String[1];
        doAnswerCaptureMdc(chain, observedCorrelationId, observedClientId);

        filter.doFilter(request, response, chain);

        assertThat(observedCorrelationId[0]).isEqualTo("corr-42");
        assertThat(observedClientId[0]).isEqualTo("client-42");
        assertThat(MDC.get(MdcKeys.CORRELATION_ID)).isNull();
        assertThat(MDC.get(MdcKeys.CLIENT_ID)).isNull();
    }

    @Test
    void generatesAFreshSpanIdPerRequestAndClearsItAfterwards() throws Exception {
        MockHttpServletRequest firstRequest = new MockHttpServletRequest("POST", "/v1/payments");
        MockHttpServletResponse firstResponse = new MockHttpServletResponse();
        FilterChain firstChain = mock(FilterChain.class);
        var firstSpanId = new String[1];
        doAnswer(invocation -> {
            firstSpanId[0] = MDC.get(MdcKeys.SPAN_ID);
            return null;
        }).when(firstChain).doFilter(any(), any());

        MockHttpServletRequest secondRequest = new MockHttpServletRequest("POST", "/v1/payments");
        MockHttpServletResponse secondResponse = new MockHttpServletResponse();
        FilterChain secondChain = mock(FilterChain.class);
        var secondSpanId = new String[1];
        doAnswer(invocation -> {
            secondSpanId[0] = MDC.get(MdcKeys.SPAN_ID);
            return null;
        }).when(secondChain).doFilter(any(), any());

        filter.doFilter(firstRequest, firstResponse, firstChain);
        filter.doFilter(secondRequest, secondResponse, secondChain);

        assertThat(firstSpanId[0]).isNotBlank();
        assertThat(secondSpanId[0]).isNotBlank();
        assertThat(firstSpanId[0]).isNotEqualTo(secondSpanId[0]);
        assertThat(MDC.get(MdcKeys.SPAN_ID)).isNull();
    }

    @Test
    void ignoresBlankClientIdHeader() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/v1/payments");
        request.addHeader(CorrelationIdFilter.CLIENT_ID_HEADER, "   ");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);
        var observedClientId = new String[]{"untouched"};
        doAnswerCaptureMdc(chain, new String[1], observedClientId);

        filter.doFilter(request, response, chain);

        assertThat(observedClientId[0]).isNull();
    }

    @Test
    void clearsMdcEvenWhenTheChainThrows() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/v1/payments");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);
        doThrow(new IOException("boom")).when(chain).doFilter(any(), any());

        assertThatThrownBy(() -> filter.doFilter(request, response, chain)).isInstanceOf(IOException.class);

        assertThat(MDC.get(MdcKeys.CORRELATION_ID)).isNull();
        assertThat(MDC.get(MdcKeys.SPAN_ID)).isNull();
        assertThat(MDC.get(MdcKeys.CLIENT_ID)).isNull();
    }

    private static void doAnswerCaptureMdc(FilterChain chain, String[] correlationOut, String[] clientOut)
            throws Exception {
        doAnswer(invocation -> {
            correlationOut[0] = MDC.get(MdcKeys.CORRELATION_ID);
            clientOut[0] = MDC.get(MdcKeys.CLIENT_ID);
            return null;
        }).when(chain).doFilter(any(), any());
    }
}
