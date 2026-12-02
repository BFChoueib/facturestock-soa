package com.choueib.tax.endpoint;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Integration test of the SOAP service: the real application on a random port, a real
 * PostgreSQL (Testcontainers) and real SOAP messages sent over HTTP.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.datasource.password=unused")
@Testcontainers
class TaxSoapIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    private TestRestTemplate rest;

    private String soap(String bodyXml) {
        String envelope = "<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\" "
                + "xmlns:t=\"http://facturestock.com/tax/v1\"><soapenv:Header/><soapenv:Body>"
                + bodyXml + "</soapenv:Body></soapenv:Envelope>";
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType("text/xml; charset=utf-8"));
        return rest.postForEntity("/ws", new HttpEntity<>(envelope, headers), String.class).getBody();
    }

    @Test
    void validate_tax_id_accepts_a_valid_id() {
        String response = soap("<t:ValidateTaxIdRequest><t:taxId>1234567A</t:taxId></t:ValidateTaxIdRequest>");

        assertThat(response).containsPattern("<(\\w+:)?valid>true</(\\w+:)?valid>");
    }

    @Test
    void validate_tax_id_refuses_a_wrong_format() {
        String response = soap("<t:ValidateTaxIdRequest><t:taxId>12345</t:taxId></t:ValidateTaxIdRequest>");

        assertThat(response).containsPattern("<(\\w+:)?valid>false</(\\w+:)?valid>");
    }

    @Test
    void a_blank_tax_id_returns_a_soap_fault() {
        String response = soap("<t:ValidateTaxIdRequest><t:taxId></t:taxId></t:ValidateTaxIdRequest>");

        assertThat(response).contains("Fault").contains("Client").contains("INVALID_REQUEST");
    }

    @Test
    void compute_tax_returns_the_totals() {
        String response = soap("<t:ComputeTaxRequest>"
                + "<t:line><t:description>Laptop</t:description><t:amount>100.000</t:amount>"
                + "<t:category>STANDARD</t:category></t:line>"
                + "<t:line><t:description>Book</t:description><t:amount>50.000</t:amount>"
                + "<t:category>REDUCED</t:category></t:line>"
                + "</t:ComputeTaxRequest>");

        assertThat(response).contains("22.500").contains("173.500");
    }

    @Test
    void an_unknown_tax_category_returns_a_soap_fault() {
        String response = soap("<t:ComputeTaxRequest><t:line><t:amount>10.000</t:amount>"
                + "<t:category>XYZ</t:category></t:line></t:ComputeTaxRequest>");

        assertThat(response).contains("Fault").contains("UNKNOWN_TAX_CATEGORY");
    }

    @Test
    void the_wsdl_is_generated_from_the_xsd() {
        String wsdl = rest.getForObject("/ws/tax.wsdl", String.class);

        assertThat(wsdl).contains("definitions").contains("ValidateTaxId").contains("ComputeTax");
    }
}