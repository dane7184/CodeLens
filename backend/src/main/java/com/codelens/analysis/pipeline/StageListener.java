package com.codelens.analysis.pipeline;

import com.codelens.analysis.model.AnalysisStage;

@FunctionalInterface
public interface StageListener {

    StageListener NONE = stage -> { };

    void onStage(AnalysisStage stage);
}
