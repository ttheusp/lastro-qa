package com.example.payments.uat.base;

import org.testng.IRetryAnalyzer;
import org.testng.ITestResult;

/** Repete o teste até 2 vezes quando o ambiente oscila. */
public class Retry implements IRetryAnalyzer {

    private int tentativas;

    @Override
    public boolean retry(ITestResult result) {
        return tentativas++ < 2;
    }
}
