package com.miniprojects.learnandassessportal.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.format.FormatterRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

	@Value("${app.upload-dir:uploads}")
	private String uploadDir;

	private final StringToAssessmentIdConverter stringToAssessmentIdConverter;
	private final StringToCourseIdConverter stringToCourseIdConverter;

	public WebConfig(
			StringToAssessmentIdConverter stringToAssessmentIdConverter,
			StringToCourseIdConverter stringToCourseIdConverter) {
		this.stringToAssessmentIdConverter = stringToAssessmentIdConverter;
		this.stringToCourseIdConverter = stringToCourseIdConverter;
	}

	@Override
	public void addFormatters(FormatterRegistry registry) {
		registry.addConverter(stringToAssessmentIdConverter);
		registry.addConverter(stringToCourseIdConverter);
	}

	@Override
	public void addResourceHandlers(ResourceHandlerRegistry registry) {
		registry.addResourceHandler("/uploads/**")
				.addResourceLocations("file:" + uploadDir + "/");
	}
}
