package com.choueib.facturestock.client;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.oxm.jaxb.Jaxb2Marshaller;
import org.springframework.ws.client.core.WebServiceTemplate;
import org.springframework.ws.transport.http.ClientHttpRequestMessageSender;

@Configuration
public class TaxClientConfig {

    @Bean
    public Jaxb2Marshaller taxMarshaller() {
        Jaxb2Marshaller marshaller = new Jaxb2Marshaller();
        // package generated from tax.xsd
        marshaller.setContextPath("com.choueib.facturestock.tax.ws");
        return marshaller;
    }

    @Bean
    public WebServiceTemplate taxWebServiceTemplate(
            Jaxb2Marshaller taxMarshaller,
            @Value("${tax.soap.connect-timeout-ms:2000}") int connectTimeoutMs,
            @Value("${tax.soap.read-timeout-ms:3000}") int readTimeoutMs) {

        // explicit timeouts on every SOAP call (brief requirement)
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(connectTimeoutMs);
        requestFactory.setReadTimeout(readTimeoutMs);

        WebServiceTemplate template = new WebServiceTemplate();
        template.setMarshaller(taxMarshaller);
        template.setUnmarshaller(taxMarshaller);
        template.setMessageSender(new ClientHttpRequestMessageSender(requestFactory));
        return template;
    }
}