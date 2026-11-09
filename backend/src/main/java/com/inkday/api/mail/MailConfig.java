package com.inkday.api.mail;

import java.util.Locale;

import com.inkday.api.config.InkdayProperties;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Picks how emails go out, from {@code inkday.mail.type}. */
@Configuration(proxyBeanMethods = false)
class MailConfig {

	@Bean
	MailSender mailSender(InkdayProperties properties) {
		InkdayProperties.Mail mail = properties.mail();
		return switch (mail.type().strip().toLowerCase(Locale.ROOT)) {
			case "log" -> new LogMailSender();
			case "azure" -> new AzureMailSender(mail.endpoint(), mail.from());
			default -> throw new IllegalStateException("inkday.mail.type must be 'log' or 'azure', not '" + mail.type() + "'");
		};
	}

}
