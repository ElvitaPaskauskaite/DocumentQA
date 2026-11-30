package com.example.documentqa;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

// Tells Spring how to build the AnswerService the REST API uses. It goes through
// Pipeline.build, the same set-up as Main and Evaluator, so the API answers with
// exactly the system that was evaluated. Runs once at startup: documents are loaded
// and indexed before the first request, not on every question.
@Configuration
public class PipelineConfig {

	// Built once at start-up. Both beans below come from this one Pipeline, so documents
	// uploaded through the API go into the same store that questions are answered from
	@Bean
	public Pipeline pipeline() throws Exception {
		return Pipeline.build(new AppConfig("application.properties"));
	}

	// Spring passes in the Pipeline bean above, because the parameter type matches
	@Bean
	public AnswerService answerService(Pipeline pipeline) {
		return pipeline.answerService();
	}

	@Bean
	public DocumentService documentService(Pipeline pipeline) {
		return pipeline.documentService();
	}
}