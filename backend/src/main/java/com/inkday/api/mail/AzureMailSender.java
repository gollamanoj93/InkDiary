package com.inkday.api.mail;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.azure.communication.email.EmailClient;
import com.azure.communication.email.EmailClientBuilder;
import com.azure.communication.email.models.EmailMessage;
import com.azure.identity.DefaultAzureCredentialBuilder;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.DisposableBean;

/**
 * Production: sends through Azure Communication Services Email, signed in with the app's managed
 * identity (no connection string to store). Sending happens on a background thread, so a slow mail
 * service never slows a request, and response times don't reveal whether an address has an account.
 */
class AzureMailSender implements MailSender, DisposableBean {

	private static final Logger log = LoggerFactory.getLogger(AzureMailSender.class);

	private final EmailClient client;

	private final String from;

	private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

	AzureMailSender(String endpoint, String from) {
		if (endpoint == null || endpoint.isBlank()) {
			throw new IllegalStateException("inkday.mail.endpoint (INKDAY_MAIL_ENDPOINT) must be set when inkday.mail.type=azure");
		}
		this.client = new EmailClientBuilder().endpoint(endpoint)
			.credential(new DefaultAzureCredentialBuilder().build())
			.buildClient();
		this.from = from;
	}

	@Override
	public void send(String to, String subject, String plainText) {
		EmailMessage message = new EmailMessage().setSenderAddress(this.from)
			.setToRecipients(to)
			.setSubject(subject)
			.setBodyPlainText(plainText);
		this.executor.execute(() -> {
			try {
				this.client.beginSend(message).waitForCompletion();
			}
			catch (RuntimeException ex) {
				log.error("Could not send email '{}'", subject, ex);
			}
		});
	}

	@Override
	public void destroy() {
		this.executor.close();
	}

}
