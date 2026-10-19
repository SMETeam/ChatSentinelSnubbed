package dev._2lstudios.chatsentinel.shared.modules;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev._2lstudios.chatsentinel.shared.chat.ChatEventResult;
import dev._2lstudios.chatsentinel.shared.chat.ChatPlayer;
import dev._2lstudios.chatsentinel.shared.utils.PatternUtil;

public class BlacklistModerationModule extends ModerationModule {
	private ModuleManager moduleManager;

	private boolean fakeMessage;
  	private boolean blockRawMessage;
	private Pattern pattern;

	private boolean censorshipEnabled;
	private String censorshipReplacement;

	public BlacklistModerationModule(ModuleManager moduleManager) {
		this.moduleManager = moduleManager;
	}

	public void loadData(boolean enabled, boolean fakeMessage, boolean censorshipEnabled, String censorshipReplacement, int maxWarns,
        String warnNotification, String[] commands, String[] patterns, boolean blockRawMessage) {
		setEnabled(enabled);
		setMaxWarns(maxWarns);
		setWarnNotification(warnNotification);
		setCommands(commands);
		this.fakeMessage = fakeMessage;
		this.censorshipEnabled = censorshipEnabled;
		this.censorshipReplacement = censorshipReplacement;
		this.pattern = PatternUtil.compile(patterns);
		this.blockRawMessage = blockRawMessage;
	}

	public boolean isFakeMessage() {
		return this.fakeMessage;
	}

	public boolean isCensorshipEnabled() {
		return censorshipEnabled;
	}

	public String getCensorshipReplacement() {
		return censorshipReplacement;
	}

	public boolean isBlockRawMessage() {
		return this.blockRawMessage;
	}

	public Pattern getPattern() {
		return pattern;
	}

	@Override
	public ChatEventResult processEvent(ChatPlayer chatPlayer, MessagesModule messagesModule, String playerName,
			String message, String lang) {
		if (!isEnabled()) {
			return null;
		}

		boolean cancelled = false;
		boolean hide = false;

		GeneralModule generalModule = moduleManager.getGeneralModule();
		WhitelistModule whitelistModule = moduleManager.getWhitelistModule();

		String sanitizedMessage = maskProtectedText(message, generalModule, whitelistModule);

		// Remove the command part
		if (sanitizedMessage.startsWith("/") && sanitizedMessage.contains(" ")) {
			sanitizedMessage = sanitizedMessage.substring(sanitizedMessage.indexOf(" "));
		}

		// Sanitize the remaining message without restoring the protected text jajaja
		if (generalModule.isSanitizeEnabled()) {
			sanitizedMessage = generalModule.sanitize(sanitizedMessage);
		}

		Matcher matcher = pattern.matcher(sanitizedMessage);
		if (matcher.find()) {
			LinkedHashSet<String> matches = new LinkedHashSet<>();
			do {
				String match = matcher.group();
				if (match != null && !match.isEmpty()) {
					matches.add(match);
				}
			} while (matcher.find());

			String matchedWord = String.join(", ", matches); // Join all matched words so like SWEAR, SWEAR etc hopefully
			if (isFakeMessage()) {
				hide = true;
			} else if (isCensorshipEnabled()) {
				String censoredMessage = censorUnprotected(message, generalModule, whitelistModule);
				if (censoredMessage.equals(message)) {
					cancelled = true;
				} else {
					message = censoredMessage;
				}
			} else if (isBlockRawMessage()) {
				cancelled = true;
			}

			ChatEventResult result = new ChatEventResult(message, cancelled, hide);
			result.setMatchedWord(matchedWord);
			return result;
		}

		return null;
	}

	private String maskProtectedText(String message, GeneralModule generalModule, WhitelistModule whitelistModule) {
		char[] chars = message.toCharArray();
		if (generalModule.isSanitizeNames()) {
			maskMatches(chars, message, generalModule.getNicknamesPattern());
		}
		if (whitelistModule.isEnabled()) {
			maskMatches(chars, message, whitelistModule.getPattern());
		}
		return new String(chars);
	}

	private static void maskMatches(char[] chars, String message, Pattern protectedPattern) {
		Matcher matcher = protectedPattern.matcher(message);
		while (matcher.find()) {
			Arrays.fill(chars, matcher.start(), matcher.end(), ' ');
		}
	}

	private String censorUnprotected(String message, GeneralModule generalModule, WhitelistModule whitelistModule) {
		String checkable = maskProtectedText(message, generalModule, whitelistModule);
		Matcher matcher = pattern.matcher(checkable);
		StringBuilder censored = new StringBuilder();
		int previousEnd = 0;
		while (matcher.find()) {
			censored.append(message, previousEnd, matcher.start());
			censored.append(censorshipReplacement);
			previousEnd = matcher.end();
		}
		censored.append(message, previousEnd, message.length());
		return censored.toString();
	}

	@Override
	public String getName() {
		return "Blacklist";
	}
}
