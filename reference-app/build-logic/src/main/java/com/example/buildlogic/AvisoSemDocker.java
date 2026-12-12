package com.example.buildlogic;

import org.gradle.api.flow.FlowAction;
import org.gradle.api.flow.FlowParameters;
import org.gradle.api.logging.Logging;

/** Aviso no fim do build com -PsemDocker, para um resultado verde não passar por verificação completa. */
public class AvisoSemDocker implements FlowAction<FlowParameters.None> {

    @Override
    public void execute(FlowParameters.None parameters) {
        Logging.getLogger(AvisoSemDocker.class).warn(
                "\nAVISO: -PsemDocker ligado: os testes integrados e funcionais foram PULADOS. Este build não os verificou.");
    }
}
