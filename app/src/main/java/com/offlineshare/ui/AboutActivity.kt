package com.offlineshare.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import com.offlineshare.BuildConfig
import com.offlineshare.R
import com.offlineshare.databinding.ActivityAboutBinding

/**
 * About screen: team credit, developer, why Naghl Now, version, emails.
 */
class AboutActivity : BaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val binding = ActivityAboutBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.toolbar.setNavigationOnClickListener { finish() }
        binding.toolbar.title = getString(R.string.about)
        binding.tvVersion.text = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
        binding.tvTeamCredit.text = getString(R.string.team_credit)
        binding.tvDeveloper.text = getString(R.string.about_contact_block)
        binding.tvWhy.text = getString(R.string.why_body)
        binding.tvBody.text = getString(R.string.about_body)
        binding.btnEmail.setOnClickListener {
            try {
                startActivity(
                    Intent(
                        Intent.ACTION_SENDTO,
                        Uri.parse("mailto:mahditariri@gmail.com?subject=NaghlNow")
                    )
                )
            } catch (_: Exception) {
            }
        }
        binding.btnEmail.setOnLongClickListener {
            try {
                startActivity(
                    Intent(
                        Intent.ACTION_SENDTO,
                        Uri.parse("mailto:newdevelopmentir@gmail.com?subject=NaghlNow")
                    )
                )
            } catch (_: Exception) {
            }
            true
        }
    }
}
