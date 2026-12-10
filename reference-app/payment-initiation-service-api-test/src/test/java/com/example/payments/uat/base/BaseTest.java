package com.example.payments.uat.base;

import io.restassured.RestAssured;
import org.testng.annotations.BeforeClass;

public abstract class BaseTest {

    public static final String PAYMENTS = "/payments";

    @BeforeClass(alwaysRun = true)
    public void setUpBase() {
        RestAssured.baseURI = Config.get("payment-initiation.url");
        RestAssured.enableLoggingOfRequestAndResponseIfValidationFails();
    }
}
