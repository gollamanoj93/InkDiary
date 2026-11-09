package com.inkday.api.mail;

/** Sends account emails (password reset, address verification). */
public interface MailSender {

	/** Sends in the background; failures are logged, never shown to the person who triggered them. */
	void send(String to, String subject, String plainText);

}
